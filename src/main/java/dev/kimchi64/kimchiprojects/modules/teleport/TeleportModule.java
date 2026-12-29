package dev.kimchi64.kimchiprojects.modules.teleport;

import com.mojang.brigadier.Command;
import dev.kimchi64.kimchiprojects.KimchiProjectsCorePlugin;
import dev.kimchi64.kimchiprojects.core.PluginModule;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * Teleport commands: /shigen (resource world) and /spawn (main world spawn).
 *
 * <p>Commands are registered once through the lifecycle API, so each command
 * checks whether this module is currently enabled before doing anything.
 * That keeps /kimchiprojects reload able to switch the module off.
 *
 * <p>Planned later, with this split in mind: /home goes to the world
 * (dimension) the player registered, while /xtp only takes coordinates and
 * stays in the world the player is currently in.
 */
public final class TeleportModule implements PluginModule {

    private final KimchiProjectsCorePlugin plugin;
    private ScheduledTask resetTask;
    private ScheduledTask restartTask;
    private LocalDateTime restartAt;
    private final Set<String> warnedRestart = new HashSet<>();
    private boolean resetClosed;
    private final Set<Long> warnedMinutes = new HashSet<>();

    public TeleportModule(KimchiProjectsCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "teleport";
    }

    @Override
    public String displayName() {
        return "Teleport commands (/shigen, /spawn)";
    }

    @Override
    public void onEnable() {
        // Commands are registered in registerCommands. Log whether the
        // resource world is loaded so a missing datapack shows up early.
        String worldName = plugin.getConfig().getString("modules.teleport.resource-world", "minecraft:shigen");
        World world = findWorld(worldName);
        if (world == null) {
            plugin.getLogger().warning("Resource world '" + worldName + "' is not loaded. "
                    + "Install the shigen datapack (see server-setup/) and restart.");
        } else {
            plugin.getLogger().info("Resource world '" + worldName + "' found.");
            applyRestrictions(world);
        }
        applyKeepInventory();
        startResetWatcher();
        startRestartWatcher();
    }

    // ---- Daily restart ----
    //
    // The plugin shuts the server down at the configured time every day and
    // Docker (restart: unless-stopped) brings the container back. Warnings
    // go out at the configured minutes/seconds before, then a per-second
    // countdown. On the weekly reset day the reset runs instead of a plain
    // restart, so both share the same shutdown.

    private void startRestartWatcher() {
        if (!plugin.getConfig().getBoolean("modules.teleport.restart.enabled", true)) {
            return;
        }
        restartAt = nextRestart(LocalDateTime.now(zone()));
        restartTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(
                plugin, task -> checkRestart(), 20L, 20L);
        plugin.getLogger().info("Daily restart scheduled at "
                + plugin.getConfig().getString("modules.teleport.restart.time", "04:00")
                + " (" + zone() + "), next at " + restartAt);
    }

    private LocalDateTime nextRestart(LocalDateTime now) {
        LocalTime time = LocalTime.parse(
                plugin.getConfig().getString("modules.teleport.restart.time", "04:00"));
        LocalDateTime candidate = now.toLocalDate().atTime(time);
        if (!candidate.isAfter(now)) {
            candidate = candidate.plusDays(1);
        }
        return candidate;
    }

    private boolean resetDueAt(LocalDateTime when) {
        if (!plugin.getConfig().getBoolean("modules.teleport.reset.enabled", true)) {
            return false;
        }
        // The reset scheduled most recently before/at the restart time.
        LocalDateTime scheduled = nextReset(when);
        if (scheduled.isAfter(when)) {
            scheduled = scheduled.minusWeeks(1);
        }
        return lastResetTime().isBefore(scheduled);
    }

    private void checkRestart() {
        LocalDateTime now = LocalDateTime.now(zone());
        long secondsLeft = (long) Math.ceil(Duration.between(now, restartAt).toMillis() / 1000.0);
        boolean withReset = resetDueAt(restartAt);
        String suffix = withReset ? "（資源ワールドのリセットも行うよ）" : "";

        for (int warn : plugin.getConfig().getIntegerList("modules.teleport.restart.warn-minutes")) {
            if (secondsLeft == warn * 60L && warnedRestart.add("m" + warn)) {
                broadcast("サーバーはあと" + warn + "分で再起動するよ。" + suffix);
            }
        }
        for (int warn : plugin.getConfig().getIntegerList("modules.teleport.restart.warn-seconds")) {
            if (secondsLeft == warn && warnedRestart.add("s" + warn)) {
                broadcast("サーバーはあと" + warn + "秒で再起動するよ。" + suffix);
            }
        }
        int countdown = plugin.getConfig().getInt("modules.teleport.restart.countdown-seconds", 10);
        if (secondsLeft <= countdown && secondsLeft > 0 && warnedRestart.add("c" + secondsLeft)) {
            broadcast("再起動まであと" + secondsLeft + "秒");
        }
        if (secondsLeft <= 0) {
            restartTask.cancel();
            if (withReset) {
                runReset();
            } else {
                broadcast("サーバー再起動");
                Bukkit.shutdown();
            }
        }
    }

    /**
     * Applies configurable restrictions: world border size and PvP.
     * Folia requires server settings to change on the global region thread.
     */
    private void applyRestrictions(World world) {
        Bukkit.getGlobalRegionScheduler().execute(plugin, () -> applyRestrictionsNow(world));
    }

    private void applyRestrictionsNow(World world) {
        int radius = plugin.getConfig().getInt("modules.teleport.restrictions.border-radius", 0);
        if (radius > 0) {
            world.getWorldBorder().setCenter(world.getSpawnLocation());
            world.getWorldBorder().setSize(radius * 2.0);
            plugin.getLogger().info("Resource world border radius set to " + radius + ".");
        }
        boolean pvp = plugin.getConfig().getBoolean("modules.teleport.restrictions.pvp", false);
        world.setPVP(pvp);
    }

    // ---- Weekly reset ----
    //
    // Folia cannot unload or delete a world while running, so a reset works
    // like this: when the scheduled time arrives, players in the resource
    // world are sent to spawn, a flag file is written, and the server shuts
    // down. Docker restarts the container, and the PRE_START_SCRIPT
    // (server-setup/shigen-reset.sh) deletes the dimension folder before
    // the server starts again, so a fresh world is generated.
    // With action: close, the server stays up and /shigen just refuses
    // entry until the world is reset by hand and the server restarts.

    private void startResetWatcher() {
        if (!plugin.getConfig().getBoolean("modules.teleport.reset.enabled", true)) {
            return;
        }
        // Check once a minute on the global region scheduler (Folia-safe).
        resetTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(
                plugin, task -> checkReset(), 20L * 60, 20L * 60);
        plugin.getLogger().info("Resource world reset scheduled: "
                + plugin.getConfig().getString("modules.teleport.reset.day", "MONDAY") + " "
                + plugin.getConfig().getString("modules.teleport.reset.time", "04:00")
                + " (" + zone() + "), next at " + nextReset(LocalDateTime.now(zone())));
    }

    private ZoneId zone() {
        return ZoneId.of(plugin.getConfig().getString("modules.teleport.reset.timezone", "Asia/Tokyo"));
    }

    private LocalDateTime nextReset(LocalDateTime now) {
        DayOfWeek day = DayOfWeek.valueOf(
                plugin.getConfig().getString("modules.teleport.reset.day", "MONDAY").toUpperCase());
        LocalTime time = LocalTime.parse(
                plugin.getConfig().getString("modules.teleport.reset.time", "04:00"));
        LocalDateTime candidate = now.toLocalDate().with(day).atTime(time);
        if (!candidate.isAfter(now)) {
            candidate = candidate.plusWeeks(1);
        }
        return candidate;
    }

    private void checkReset() {
        // When the daily restart is on, it owns the shutdown and the
        // warnings; the reset runs as part of that restart.
        if (plugin.getConfig().getBoolean("modules.teleport.restart.enabled", true)) {
            return;
        }
        LocalDateTime now = LocalDateTime.now(zone());
        LocalDateTime next = nextReset(now);
        long minutesLeft = Duration.between(now, next).toMinutes();

        for (int warn : plugin.getConfig().getIntegerList("modules.teleport.reset.warn-minutes")) {
            if (minutesLeft == warn && warnedMinutes.add((long) warn)) {
                broadcast("資源ワールドはあと" + warn + "分でリセットされるよ。持ち物を持って /spawn で戻ってね。");
            }
        }
        if (minutesLeft > 7 * 24 * 60 - 1) {
            warnedMinutes.clear();
        }

        // Due when the most recent scheduled time has passed since last reset.
        LocalDateTime lastScheduled = next.minusWeeks(1);
        if (lastResetTime().isBefore(lastScheduled)) {
            runReset();
        }
    }

    private Path stateFile() {
        return plugin.getDataFolder().toPath().resolve("shigen-last-reset.txt");
    }

    private LocalDateTime lastResetTime() {
        try {
            if (Files.exists(stateFile())) {
                return LocalDateTime.parse(Files.readString(stateFile()).trim());
            }
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("Could not read reset state: " + e.getMessage());
        }
        // First run: treat now as the last reset so it does not fire at once.
        LocalDateTime now = LocalDateTime.now(zone());
        writeState(now);
        return now;
    }

    private void writeState(LocalDateTime time) {
        try {
            Files.createDirectories(plugin.getDataFolder().toPath());
            Files.writeString(stateFile(), time.toString());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not write reset state: " + e.getMessage());
        }
    }

    private void runReset() {
        String action = plugin.getConfig().getString("modules.teleport.reset.action", "shutdown");
        writeState(LocalDateTime.now(zone()));
        resetClosed = true;
        broadcast("資源ワールドをリセットするよ");

        World world = findWorld(plugin.getConfig()
                .getString("modules.teleport.resource-world", "minecraft:shigen"));
        if (world != null) {
            for (Player player : world.getPlayers()) {
                teleportPlayerToSpawn(player);
            }
        }

        if (!action.equalsIgnoreCase("shutdown")) {
            broadcast("資源ワールドはリセット待ちのため入場を止めてるよ");
            return;
        }
        try {
            Files.createDirectories(plugin.getDataFolder().toPath());
            Files.writeString(plugin.getDataFolder().toPath().resolve("shigen-reset-pending"),
                    LocalDateTime.now(zone()).toString());
        } catch (IOException e) {
            plugin.getLogger().warning("Could not write reset flag: " + e.getMessage());
        }
        broadcast("サーバーを再起動して資源ワールドを作り直すよ");
        Bukkit.getGlobalRegionScheduler().runDelayed(plugin, task -> Bukkit.shutdown(), 20L * 10);
    }

    private void broadcast(String message) {
        Bukkit.getServer().sendPlainMessage(message);
        plugin.getLogger().info(message);
    }

    private void teleportPlayerToSpawn(Player player) {
        World world = findWorld(plugin.getConfig().getString("modules.teleport.spawn.world", "world"));
        if (world == null) {
            return;
        }
        double x = plugin.getConfig().getDouble("modules.teleport.spawn.x", -47.5);
        double y = plugin.getConfig().getDouble("modules.teleport.spawn.y", 65);
        double z = plugin.getConfig().getDouble("modules.teleport.spawn.z", 16.5);
        player.teleportAsync(new Location(world, x, y, z, player.getYaw(), player.getPitch()));
    }

    @Override
    public void onDisable() {
        // Commands stay registered but refuse to run while disabled.
        if (resetTask != null) {
            resetTask.cancel();
            resetTask = null;
        }
        if (restartTask != null) {
            restartTask.cancel();
            restartTask = null;
        }
        warnedRestart.clear();
    }

    private void buildEndPlatform(World end) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                end.getBlockAt(100 + dx, 48, dz).setType(Material.OBSIDIAN, false);
                for (int dy = 49; dy <= 51; dy++) {
                    Block block = end.getBlockAt(100 + dx, dy, dz);
                    if (block.getType() != Material.AIR) {
                        block.setType(Material.AIR, false);
                    }
                }
            }
        }
    }

    // ---- Keep inventory ----

    /** Sets keepInventory in every loaded dimension, if configured. */
    private void applyKeepInventory() {
        boolean keep = plugin.getConfig().getBoolean("modules.teleport.keep-inventory", true);
        Bukkit.getGlobalRegionScheduler().execute(plugin, () -> {
            for (World w : Bukkit.getWorlds()) {
                w.setGameRule(org.bukkit.GameRules.KEEP_INVENTORY, keep);
            }
            plugin.getLogger().info("keepInventory=" + keep + " applied to "
                    + Bukkit.getWorlds().size() + " dimensions.");
        });
    }

    private String resourceWorldName() {
        return plugin.getConfig().getString("modules.teleport.resource-world", "minecraft:shigen");
    }

    private boolean isWorld(World world, String configKey, String fallback) {
        String name = plugin.getConfig().getString(configKey, fallback);
        NamespacedKey key = NamespacedKey.fromString(name);
        if (key != null && key.equals(world.getKey())) {
            return true;
        }
        World target = findWorld(name);
        return target != null && target.equals(world);
    }

    public void registerCommands(Commands commands) {
        commands.register(
                Commands.literal("shigen")
                        .executes(context -> teleportToResourceWorld(context.getSource().getSender()))
                        .then(Commands.literal("nether")
                                .executes(context -> teleportToResourceDimension(
                                        context.getSource().getSender(), "nether")))
                        .then(Commands.literal("end")
                                .executes(context -> teleportToResourceDimension(
                                        context.getSource().getSender(), "end")))
                        .build(),
                "Teleport to the resource world.",
                List.of());

        commands.register(
                Commands.literal("spawn")
                        .executes(context -> teleportToSpawn(context.getSource().getSender()))
                        .build(),
                "Teleport to the main world spawn.",
                List.of());
    }

    private int teleportToResourceWorld(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return 0;
        }
        String worldName = plugin.getConfig().getString("modules.teleport.resource-world", "minecraft:shigen");
        World world = findWorld(worldName);
        if (world == null) {
            player.sendPlainMessage("資源ワールドが読み込まれていないよ サーバー側の設定を確認してね Code:01");
            return 0;
        }
        if (resetClosed) {
            player.sendPlainMessage("資源ワールドはリセット待ちで入場を止めてるよ 再起動後にまた来てね");
            return 0;
        }
        if (player.getWorld().equals(world)) {
            player.sendPlainMessage("もう資源ワールドにいるよ");
            return Command.SINGLE_SUCCESS;
        }
        player.teleportAsync(world.getSpawnLocation()).thenAccept(success -> {
            if (success) {
                player.sendPlainMessage("資源ワールドへ移動したよ！ 戻るときは/spawnで戻れるよ\nログアウト時は通常ワールドに戻ってログアウトしてね");
            } else {
                player.sendPlainMessage("移動に失敗したみたい もう一度試してね");
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    /** /shigen nether and /shigen end: direct travel to those dimensions. */
    private int teleportToResourceDimension(CommandSender sender, String kind) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return 0;
        }
        boolean nether = kind.equals("nether");
        String worldName = plugin.getConfig().getString(
                nether ? "modules.teleport.resource-nether" : "modules.teleport.resource-end",
                nether ? "minecraft:shigen_nether" : "minecraft:shigen_end");
        World world = findWorld(worldName);
        if (world == null) {
            player.sendPlainMessage((nether ? "資源ネザー" : "資源エンド")
                    + "が読み込まれていないよ サーバー側の設定を確認してね Code:01");
            return 0;
        }
        if (resetClosed) {
            player.sendPlainMessage("資源ワールドはリセット待ちで入場を止めてるよ 再起動後にまた来てね");
            return 0;
        }
        if (player.getWorld().equals(world)) {
            player.sendPlainMessage("もう" + (nether ? "資源ネザー" : "資源エンド") + "にいるよ");
            return Command.SINGLE_SUCCESS;
        }
        Location target;
        if (nether) {
            // Same coordinate scaling as a nether portal from the
            // resource world; from elsewhere use the world spawn.
            if (isWorld(player.getWorld(), "modules.teleport.resource-world", "minecraft:shigen")) {
                Location from = player.getLocation();
                target = new Location(world, from.getX() / 8, from.getY(), from.getZ() / 8,
                        from.getYaw(), from.getPitch());
            } else {
                target = world.getSpawnLocation();
            }
        } else {
            target = new Location(world, 100.5, 50, 0.5, 90f, 0f);
        }
        Location destination = target;
        world.getChunkAtAsync(destination).thenRun(() ->
                Bukkit.getRegionScheduler().execute(plugin, destination, () -> {
                    if (!nether) {
                        buildEndPlatform(world);
                    }
                    player.teleportAsync(destination).thenAccept(success -> {
                        if (success) {
                            player.sendPlainMessage((nether ? "資源ネザー" : "資源エンド")
                                    + "へ移動したよ！ 戻るときは/spawnで戻れるよ\n"
                                    + "ログアウト時は通常ワールドに戻ってログアウトしてね");
                        } else {
                            player.sendPlainMessage("移動に失敗したみたい もう一度試してね");
                        }
                    });
                }));
        return Command.SINGLE_SUCCESS;
    }

    private int teleportToSpawn(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return 0;
        }
        String worldName = plugin.getConfig().getString("modules.teleport.spawn.world", "world");
        World world = findWorld(worldName);
        if (world == null) {
            player.sendPlainMessage("通常ワールドが見つからないよ Code:02");
            return 0;
        }
        double x = plugin.getConfig().getDouble("modules.teleport.spawn.x", -47.5);
        double y = plugin.getConfig().getDouble("modules.teleport.spawn.y", 65);
        double z = plugin.getConfig().getDouble("modules.teleport.spawn.z", 16.5);
        Location target = new Location(world, x, y, z, player.getYaw(), player.getPitch());
        player.teleportAsync(target).thenAccept(success -> {
            if (success) {
                player.sendPlainMessage("スポーンに戻ったよ");
            } else {
                player.sendPlainMessage("移動に失敗したみたい もう一度試してね");
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    /** Finds a world by plain name ("world") or namespaced key ("minecraft:shigen"). */
    private World findWorld(String name) {
        World world = Bukkit.getWorld(name);
        if (world == null && name.contains(":")) {
            NamespacedKey key = NamespacedKey.fromString(name);
            if (key != null) {
                world = Bukkit.getWorld(key);
                if (world == null) {
                    for (World candidate : Bukkit.getWorlds()) {
                        if (key.equals(candidate.getKey())) {
                            world = candidate;
                            break;
                        }
                    }
                }
            }
        }
        return world;
    }

    private Player requirePlayer(CommandSender sender) {
        if (!plugin.moduleManager().isEnabled(id())) {
            sender.sendPlainMessage("teleportモジュールが無効になってるよ");
            return null;
        }
        if (sender instanceof Player player) {
            return player;
        }
        sender.sendPlainMessage("このコマンドはプレイヤーだけが使えるよ");
        return null;
    }
}
