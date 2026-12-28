package org.cryptofyre.essentialUtils.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigMigratorTest {

    @Test
    void mergeConfigsPreservesNestedValuesAndCommentsWithLfAndCrlf() throws Exception {
        String defaultYaml = """
            # Header comment
            config-version: 1
            modules:
              treeFeller:
                enabled: true # inline comment
                maxBlocks: 200
              veinMiner:
                maxOres: 64
            tabMenu:
              header:
                logoText: "Server Name"
            """.replace("\n", "\r\n");

        YamlConfiguration userConfig = new YamlConfiguration();
        userConfig.set("config-version", 0);
        userConfig.set("modules.treeFeller.enabled", false);
        userConfig.set("modules.treeFeller.maxBlocks", 350);
        userConfig.set("tabMenu.header.logoText", "My Awesome Server");

        String merged = ConfigMigrator.mergeConfigs(defaultYaml, userConfig, 1);

        assertFalse(merged.contains("\r"), "CRLF should be normalized to LF");
        assertTrue(merged.contains("# Header comment"), "Top-level comment must be preserved");
        assertTrue(merged.contains("# inline comment"), "Inline comment must be preserved");

        YamlConfiguration parsed = new YamlConfiguration();
        parsed.loadFromString(merged);

        assertEquals(1, parsed.getInt("config-version"));
        assertFalse(parsed.getBoolean("modules.treeFeller.enabled"));
        assertEquals(350, parsed.getInt("modules.treeFeller.maxBlocks"));
        assertEquals(64, parsed.getInt("modules.veinMiner.maxOres"), "Missing key should keep default");
        assertEquals("My Awesome Server", parsed.getString("tabMenu.header.logoText"));
    }

    @Test
    void mergeConfigsEscapesSpecialCharactersInStrings() throws Exception {
        String defaultYaml = """
            config-version: 1
            tabMenu:
              header:
                logoText: "Default"
            """;

        YamlConfiguration userConfig = new YamlConfiguration();
        userConfig.set("tabMenu.header.logoText", "Hello \"World\" #1: Test");

        String merged = ConfigMigrator.mergeConfigs(defaultYaml, userConfig, 2);

        YamlConfiguration parsed = new YamlConfiguration();
        parsed.loadFromString(merged);

        assertEquals(2, parsed.getInt("config-version"));
        assertEquals("Hello \"World\" #1: Test", parsed.getString("tabMenu.header.logoText"));
    }
}
