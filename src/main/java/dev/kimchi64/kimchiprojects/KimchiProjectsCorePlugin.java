package dev.kimchi64.kimchiprojects;

import dev.kimchi64.kimchiprojects.core.CoreCommand;
import dev.kimchi64.kimchiprojects.core.ModuleManager;
import dev.kimchi64.kimchiprojects.modules.teleport.TeleportModule;
import dev.kimchi64.kimchiprojects.modules.welcome.WelcomeModule;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.bukkit.configuration.file.YamlConfiguration;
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
        ensureConfig();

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
        ensureConfig();
        enableModulesFromConfig();
    }

    public ModuleManager moduleManager() {
        return moduleManager;
    }

    /**
     * Makes sure plugins/KimchiProjectsCore/config.yml exists and contains
     * every setting from the bundled config.yml. Existing values the user
     * changed are kept; only missing keys are added, so updating the jar
     * never leaves an old config without the new settings.
     */
    private void ensureConfig() {
        saveDefaultConfig();
        try (InputStream in = getResource("config.yml")) {
            if (in == null) {
                return;
            }
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(in, StandardCharsets.UTF_8));
            boolean changed = false;
            for (String key : defaults.getKeys(true)) {
                if (!defaults.isConfigurationSection(key) && !getConfig().isSet(key)) {
                    getConfig().set(key, defaults.get(key));
                    changed = true;
                }
            }
            if (changed) {
                saveConfig();
                getLogger().info("config.yml に不足していた設定を追加したよ。");
            }
        } catch (Exception e) {
            getLogger().warning("config.yml の確認に失敗したよ: " + e.getMessage());
        }
    }

    private void enableModulesFromConfig() {
        moduleManager.enableFromConfig(
                id -> getConfig().getBoolean("modules." + id + ".enabled", true),
                getLogger()::info);
    }
}
