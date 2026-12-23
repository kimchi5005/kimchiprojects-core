package dev.kimchi64.kimchiprojects.core;

import com.mojang.brigadier.Command;
import dev.kimchi64.kimchiprojects.KimchiProjectsCorePlugin;
import io.papermc.paper.command.brigadier.Commands;
import java.util.List;
import org.bukkit.command.CommandSender;

/**
 * Registers /kimchiprojects [modules|reload] as a Brigadier command.
 *
 * <p>Paper plugins declare no commands in paper-plugin.yml; they register
 * them through the lifecycle API instead.
 */
public final class CoreCommand {

    private CoreCommand() {
    }

    public static void register(Commands commands, KimchiProjectsCorePlugin plugin) {
        var node = Commands.literal("kimchiprojects")
                .requires(source -> source.getSender().hasPermission("kimchiprojects.admin"))
                .executes(context -> {
                    CommandSender sender = context.getSource().getSender();
                    sender.sendPlainMessage("KimchiProjectsCore " + plugin.getPluginMeta().getVersion());
                    sender.sendPlainMessage("Modules: " + plugin.moduleManager().statusLine());
                    sender.sendPlainMessage("Usage: /kimchiprojects [modules|reload]");
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.literal("modules")
                        .executes(context -> {
                            CommandSender sender = context.getSource().getSender();
                            for (PluginModule module : plugin.moduleManager().modules()) {
                                String state = plugin.moduleManager().isEnabled(module.id()) ? "on" : "off";
                                sender.sendPlainMessage(
                                        "- " + module.id() + " (" + module.displayName() + "): " + state);
                            }
                            return Command.SINGLE_SUCCESS;
                        }))
                .then(Commands.literal("reload")
                        .executes(context -> {
                            plugin.reloadModules();
                            context.getSource().getSender().sendPlainMessage(
                                    "Config reloaded. Modules: " + plugin.moduleManager().statusLine());
                            return Command.SINGLE_SUCCESS;
                        }))
                .build();

        commands.register(
                node,
                "Show plugin and module status, or reload the configuration.",
                List.of("kpc"));
    }
}
