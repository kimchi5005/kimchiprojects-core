package dev.kimchi64.kimchiprojects.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Holds every registered module and tracks which ones are currently enabled.
 *
 * <p>This class deliberately knows nothing about Bukkit so it can be unit
 * tested without a server.
 */
public final class ModuleManager {

    private final Map<String, PluginModule> modules = new LinkedHashMap<>();
    private final List<String> enabledIds = new ArrayList<>();

    public void register(PluginModule module) {
        if (modules.putIfAbsent(module.id(), module) != null) {
            throw new IllegalArgumentException("Duplicate module id: " + module.id());
        }
    }

    /**
     * Enables every registered module for which {@code enabledInConfig}
     * returns true, in registration order.
     */
    public void enableFromConfig(Predicate<String> enabledInConfig, Consumer<String> log) {
        for (PluginModule module : modules.values()) {
            if (!enabledInConfig.test(module.id())) {
                log.accept("Module " + module.id() + " is disabled in config.yml, skipping.");
                continue;
            }
            module.onEnable();
            enabledIds.add(module.id());
            log.accept("Module " + module.id() + " enabled.");
        }
    }

    /** Disables enabled modules in reverse order. Safe to call when none are enabled. */
    public void disableAll(Consumer<String> log) {
        for (int i = enabledIds.size() - 1; i >= 0; i--) {
            PluginModule module = modules.get(enabledIds.get(i));
            module.onDisable();
            log.accept("Module " + module.id() + " disabled.");
        }
        enabledIds.clear();
    }

    public boolean isEnabled(String id) {
        return enabledIds.contains(id);
    }

    public List<PluginModule> modules() {
        return List.copyOf(modules.values());
    }

    /** One line summary such as {@code welcome=on}. */
    public String statusLine() {
        List<String> parts = new ArrayList<>();
        for (PluginModule module : modules.values()) {
            parts.add(module.id() + "=" + (isEnabled(module.id()) ? "on" : "off"));
        }
        return String.join(", ", parts);
    }
}
