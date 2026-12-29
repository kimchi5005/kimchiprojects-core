package dev.kimchi64.kimchiprojects;

import dev.kimchi64.kimchiprojects.core.CoreCommand;
import dev.kimchi64.kimchiprojects.core.ModuleManager;
import dev.kimchi64.kimchiprojects.modules.teleport.TeleportModule;
import dev.kimchi64.kimchiprojects.modules.welcome.WelcomeModule;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Entry point of KimchiProjectsCore.
 *
 * <p>All features live in modules (see {@link dev.kimchi64.kimchiprojects.core.PluginModule}).
 * This class only wires them together: it registers every module, enables the
 * ones turned on in config.yml, and disables them again on shutdown.
 *
 * <p>The target server runs Folia, so modules must not use the legacy
 * BukkitScheduler. Use the region, entity, global region, or async
 * schedulers instead.
 */
public final class KimchiProjectsCorePlugin extends JavaPlugin {

    private final ModuleManager moduleManager = new ModuleManager();

    @Override
    public void onEnable() {
        saveDefaultConfig();

        moduleManager.register(new WelcomeModule(this));
        TeleportModule teleportModule = new TeleportModule(this);
        moduleManager.register(teleportModule);
        // Register new modules here, one line per module.

        getLifecycleManager().registerEventHandler(
                LifecycleEvents.COMMANDS,
                event -> {
                    CoreCommand.register(event.registrar(), this);
                    teleportModule.registerCommands(event.registrar());
                });

        enableModulesFromConfig();
        getLogger().info("KimchiProjectsCore enabled. Modules: " + moduleManager.statusLine());
    }

    @Override
    public void onDisable() {
        moduleManager.disableAll(getLogger()::info);
        getLogger().info("KimchiProjectsCore disabled.");
    }

    /** Reloads config.yml and restarts every module with the new settings. */
    public void reloadModules() {
        moduleManager.disableAll(getLogger()::info);
        reloadConfig();
        enableModulesFromConfig();
    }

    public ModuleManager moduleManager() {
        return moduleManager;
    }

    private void enableModulesFromConfig() {
        moduleManager.enableFromConfig(
                id -> getConfig().getBoolean("modules." + id + ".enabled", true),
                getLogger()::info);
    }
}
