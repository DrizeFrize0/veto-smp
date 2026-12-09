package io.github.drizefrize0.vetocore;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

/** A broken plugin.yml stops Paper loading VetoCore at all (9 Dec: "usage: /music (admins: ...)"). */
class PluginYmlTest {

    @Test
    void pluginYmlParses() {
        InputStream in = getClass().getClassLoader().getResourceAsStream("plugin.yml");
        assertNotNull(in, "plugin.yml on the classpath");
        Map<String, Object> yml = assertDoesNotThrow(() -> new Yaml().<Map<String, Object>>load(in));
        assertEquals("VetoCore", yml.get("name"));
        assertNotNull(yml.get("commands"));
    }
}
