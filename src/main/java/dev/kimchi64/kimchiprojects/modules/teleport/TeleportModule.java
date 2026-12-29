package dev.kimchi64.kimchiprojects.modules.teleport;

import com.mojang.brigadier.Command;
import dev.kimchi64.kimchiprojects.KimchiProjectsCorePlugin;
import dev.kimchi64.kimchiprojects.core.PluginModule;
import io.papermc.paper.command.brigadier.Commands;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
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
        String worldName = plugin.getConfig().getString("modules.teleport.resource-world", "kimchi:shigen");
        World world = findWorld(worldName);
        if (world == null) {
            plugin.getLogger().warning("Resource world '" + worldName + "' is not loaded. "
                    + "Install the shigen datapack (see server-setup/) and restart.");
        } else {
            plugin.getLogger().info("Resource world '" + worldName + "' found.");
        }
    }

    @Override
    public void onDisable() {
        // Commands stay registered but refuse to run while disabled.
    }

    public void registerCommands(Commands commands) {
        commands.register(
                Commands.literal("shigen")
                        .executes(context -> teleportToResourceWorld(context.getSource().getSender()))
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
        String worldName = plugin.getConfig().getString("modules.teleport.resource-world", "kimchi:shigen");
        World world = findWorld(worldName);
        if (world == null) {
            player.sendPlainMessage("資源ワールド（" + worldName + "）が読み込まれていないよ。サーバー側の設定を確認してね。");
            return 0;
        }
        if (player.getWorld().equals(world)) {
            player.sendPlainMessage("もう資源ワールドにいるよ。");
            return Command.SINGLE_SUCCESS;
        }
        player.teleportAsync(world.getSpawnLocation()).thenAccept(success -> {
            if (success) {
                player.sendPlainMessage("資源ワールドへ移動したよ。戻る時は /spawn ね。");
            } else {
                player.sendPlainMessage("移動に失敗したみたい。もう一度試してね。");
            }
        });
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
            player.sendPlainMessage("通常ワールド（" + worldName + "）が見つからないよ。config.yml の spawn.world を確認してね。");
            return 0;
        }
        double x = plugin.getConfig().getDouble("modules.teleport.spawn.x", -47.5);
        double y = plugin.getConfig().getDouble("modules.teleport.spawn.y", 65);
        double z = plugin.getConfig().getDouble("modules.teleport.spawn.z", 16.5);
        Location target = new Location(world, x, y, z, player.getYaw(), player.getPitch());
        player.teleportAsync(target).thenAccept(success -> {
            if (success) {
                player.sendPlainMessage("スポーンへ戻ったよ。");
            } else {
                player.sendPlainMessage("移動に失敗したみたい。もう一度試してね。");
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    /** Finds a world by plain name ("world") or namespaced key ("kimchi:shigen"). */
    private World findWorld(String name) {
        World world = Bukkit.getWorld(name);
        if (world == null && name.contains(":")) {
            NamespacedKey key = NamespacedKey.fromString(name);
            if (key != null) {
                world = Bukkit.getWorld(key);
            }
        }
        return world;
    }

    private Player requirePlayer(CommandSender sender) {
        if (!plugin.moduleManager().isEnabled(id())) {
            sender.sendPlainMessage("teleportモジュールが無効になっているよ。");
            return null;
        }
        if (sender instanceof Player player) {
            return player;
        }
        sender.sendPlainMessage("このコマンドはプレイヤーだけが使えるよ。");
        return null;
    }
}
