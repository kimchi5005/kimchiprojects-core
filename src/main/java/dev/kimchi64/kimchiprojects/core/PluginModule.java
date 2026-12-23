package dev.kimchi64.kimchiprojects.core;

/**
 * One feature of the plugin.
 *
 * <p>Each module can be turned on or off in config.yml under
 * {@code modules.<id>.enabled}. A module must clean up after itself in
 * {@link #onDisable()} (unregister listeners, cancel tasks) so that
 * {@code /kimchiprojects reload} can restart it safely.
 */
public interface PluginModule {

    /** Short lowercase id used in config.yml, for example {@code welcome}. */
    String id();

    /** Human readable name shown in logs and in /kimchiprojects modules. */
    String displayName();

    void onEnable();

    void onDisable();
}
