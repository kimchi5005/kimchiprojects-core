package dev.kimchi64.kimchiprojects.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class ModuleManagerTest {

    private static PluginModule fakeModule(String id, List<String> calls) {
        return new PluginModule() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public String displayName() {
                return id;
            }

            @Override
            public void onEnable() {
                calls.add("enable:" + id);
            }

            @Override
            public void onDisable() {
                calls.add("disable:" + id);
            }
        };
    }

    @Test
    void enablesOnlyModulesTurnedOnInConfig() {
        List<String> calls = new ArrayList<>();
        ModuleManager manager = new ModuleManager();
        manager.register(fakeModule("welcome", calls));
        manager.register(fakeModule("economy", calls));

        manager.enableFromConfig(id -> id.equals("welcome"), message -> {});

        assertEquals(List.of("enable:welcome"), calls);
        assertTrue(manager.isEnabled("welcome"));
        assertFalse(manager.isEnabled("economy"));
        assertEquals("welcome=on, economy=off", manager.statusLine());
    }

    @Test
    void disablesInReverseOrder() {
        List<String> calls = new ArrayList<>();
        ModuleManager manager = new ModuleManager();
        manager.register(fakeModule("a", calls));
        manager.register(fakeModule("b", calls));
        manager.enableFromConfig(id -> true, message -> {});

        manager.disableAll(message -> {});

        assertEquals(List.of("enable:a", "enable:b", "disable:b", "disable:a"), calls);
        assertFalse(manager.isEnabled("a"));
    }

    @Test
    void rejectsDuplicateModuleIds() {
        ModuleManager manager = new ModuleManager();
        manager.register(fakeModule("welcome", new ArrayList<>()));

        assertThrows(
                IllegalArgumentException.class,
                () -> manager.register(fakeModule("welcome", new ArrayList<>())));
    }
}
