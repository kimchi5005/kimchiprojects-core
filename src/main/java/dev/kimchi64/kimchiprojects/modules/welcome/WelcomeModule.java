package dev.kimchi64.kimchiprojects.modules.welcome;

import dev.kimchi64.kimchiprojects.KimchiProjectsCorePlugin;
import dev.kimchi64.kimchiprojects.core.PluginModule;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Example module: sends a configurable welcome message when a player joins.
 *
 * <p>Copy this package as the starting point for a new module.
 */
public final class WelcomeModule implements PluginModule, Listener {

    private final KimchiProjectsCorePlugin plugin;

    public WelcomeModule(KimchiProjectsCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "welcome";
    }

    @Override
    public String displayName() {
        return "Welcome message";
    }

    @Override
    public void onEnable() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public void onDisable() {
        HandlerList.unregisterAll(this);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        String template = plugin.getConfig().getString(
                "modules.welcome.join-message", "<green>ようこそ <player>!!</green>");
        Component message = MiniMessage.miniMessage().deserialize(
                template, Placeholder.unparsed("player", event.getPlayer().getName()));
        event.getPlayer().sendMessage(message);
    }
}
