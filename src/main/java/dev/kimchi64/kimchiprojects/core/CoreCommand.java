package dev.kimchi64.kimchiprojects.core;

import dev.kimchi64.kimchiprojects.KimchiProjectsCorePlugin;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

/** Handles /kimchiprojects [modules|reload]. */
public final class CoreCommand implements CommandExecutor, TabCompleter {

    private final KimchiProjectsCorePlugin plugin;

    public CoreCommand(KimchiProjectsCorePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args) {
        if (args.length == 0) {
            sender.sendPlainMessage("KimchiProjectsCore " + plugin.getPluginMeta().getVersion());
            sender.sendPlainMessage("Modules: " + plugin.moduleManager().statusLine());
            sender.sendPlainMessage("Usage: /" + label + " [modules|reload]");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "modules" -> {
                for (PluginModule module : plugin.moduleManager().modules()) {
                    String state = plugin.moduleManager().isEnabled(module.id()) ? "on" : "off";
                    sender.sendPlainMessage("- " + module.id() + " (" + module.displayName() + "): " + state);
                }
                return true;
            }
            case "reload" -> {
                plugin.reloadModules();
                sender.sendPlainMessage("Config reloaded. Modules: " + plugin.moduleManager().statusLine());
                return true;
            }
            default -> {
                sender.sendPlainMessage("Usage: /" + label + " [modules|reload]");
                return true;
            }
        }
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String label,
            String[] args) {
        if (args.length == 1) {
            return List.of("modules", "reload").stream()
                    .filter(option -> option.startsWith(args[0].toLowerCase()))
                    .toList();
        }
        return List.of();
    }
}
