package org.cryptofyre.essentialUtils.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/**
 * Handles config version tracking and migrations.
 * Supports:
 * - Sequential version migrations (v0 -> v1 -> v2, etc.)
 * - Smart merge that preserves user values while updating comments
 * - Key renaming, restructuring, and value transforms
 */
public class ConfigMigrator {

    /**
     * Current config version. Increment this when adding new migrations.
     */
    private static final int CURRENT_VERSION = 1;

    private final JavaPlugin plugin;

    public ConfigMigrator(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Run migrations if needed. Call this before loading the config.
     * @return true if migrations were run, false if config was already current
     */
    public boolean migrate() {
        File configFile = new File(plugin.getDataFolder(), "config.yml");
        if (!configFile.exists()) {
            plugin.saveDefaultConfig();
            return false;
        }

        plugin.reloadConfig();
        FileConfiguration config = plugin.getConfig();
        int userVersion = config.getInt("config-version", 0);

        if (userVersion >= CURRENT_VERSION) {
            return false;
        }

        plugin.getLogger().info("Migrating config from version " + userVersion + " to " + CURRENT_VERSION);

        try {
            if (userVersion < 1) {
                migrateToV1(config);
            }

            smartMerge(config);

            plugin.getLogger().info("Config migration completed successfully!");
            return true;
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Config migration failed!", e);
            createBackup(configFile, "failed-migration");
            plugin.saveResource("config.yml", true);
            return true;
        }
    }

    /**
     * Migration to version 1.
     * Baseline versioned config - smart merge adds any missing keys with defaults.
     */
    private void migrateToV1(FileConfiguration config) {
        plugin.getLogger().info("  Running migration to v1...");
    }

    /**
     * Smart merge: Updates config file with new comments and keys from defaults
     * while preserving all user-customized values.
     */
    private void smartMerge(FileConfiguration userConfig) throws IOException {
        String defaultConfigStr = readDefaultConfig();
        if (defaultConfigStr == null) {
            plugin.getLogger().warning("Could not read default config for smart merge");
            userConfig.set("config-version", CURRENT_VERSION);
            plugin.saveConfig();
            return;
        }

        YamlConfiguration defaultConfig = new YamlConfiguration();
        try {
            defaultConfig.loadFromString(defaultConfigStr);
        } catch (InvalidConfigurationException e) {
            plugin.getLogger().log(Level.WARNING, "Failed to parse default config", e);
            userConfig.set("config-version", CURRENT_VERSION);
            plugin.saveConfig();
            return;
        }

        String finalConfig = mergeConfigs(defaultConfigStr, userConfig, CURRENT_VERSION);

        File configFile = new File(plugin.getDataFolder(), "config.yml");
        createBackup(configFile, "pre-migration");
        Files.writeString(configFile.toPath(), finalConfig, StandardCharsets.UTF_8);
    }

    /**
     * Merge a default YAML template (preserving comments and formatting) with user values.
     * Normalizes CRLF to LF and properly tracks nested section headers.
     */
    public static String mergeConfigs(String defaultYaml, FileConfiguration userConfig, int targetVersion) {
        String normalized = defaultYaml.replace("\r\n", "\n").replace("\r", "\n");
        Map<String, Object> userValues = flattenConfig(userConfig);

        String[] lines = normalized.split("\n", -1);
        StringBuilder result = new StringBuilder(normalized.length() + 128);
        List<String> currentPath = new ArrayList<>();
        List<Integer> indentStack = new ArrayList<>();

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String processedLine = processLine(line, userValues, currentPath, indentStack);
            result.append(processedLine);
            if (i < lines.length - 1) {
                result.append("\n");
            }
        }

        return result.toString().replaceFirst(
            "config-version: \\d+",
            "config-version: " + targetVersion
        );
    }

    private static String processLine(
        String line,
        Map<String, Object> userValues,
        List<String> currentPath,
        List<Integer> indentStack
    ) {
        String trimmed = line.trim();
        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            return line;
        }

        // Ignore YAML sequence items when tracking key paths
        if (trimmed.startsWith("- ") || trimmed.equals("-")) {
            return line;
        }

        int colonIndex = findKeyValueColonIndex(line);
        if (colonIndex == -1) {
            return line;
        }

        String keyName = line.substring(0, colonIndex).trim();
        if (keyName.isEmpty()) {
            return line;
        }

        int indent = countLeadingSpaces(line);
        // Pop sections that are at the same or deeper indentation
        while (!indentStack.isEmpty() && indent <= indentStack.getLast()) {
            indentStack.removeLast();
            currentPath.removeLast();
        }

        String afterColon = line.substring(colonIndex + 1).trim();
        int commentIndex = findInlineCommentIndex(afterColon);
        String valueWithoutComment = commentIndex >= 0
            ? afterColon.substring(0, commentIndex).trim()
            : afterColon;

        // Always update path tracking for section headers BEFORE returning
        if (valueWithoutComment.isEmpty()) {
            currentPath.add(keyName);
            indentStack.add(indent);
            return line;
        }

        StringBuilder fullPath = new StringBuilder();
        for (String part : currentPath) {
            fullPath.append(part).append('.');
        }
        fullPath.append(keyName);
        String key = fullPath.toString();

        if (!userValues.containsKey(key)) {
            return line;
        }

        Object userValue = userValues.get(key);
        String inlineComment = "";
        if (commentIndex >= 0) {
            inlineComment = " " + afterColon.substring(commentIndex).trim();
        }

        String indentStr = line.substring(0, indent);
        String formattedValue = formatYamlValue(userValue);

        return indentStr + keyName + ": " + formattedValue + inlineComment;
    }

    private static int countLeadingSpaces(String line) {
        int count = 0;
        while (count < line.length() && line.charAt(count) == ' ') {
            count++;
        }
        return count;
    }

    private static int findKeyValueColonIndex(String line) {
        boolean inQuotes = false;
        char quoteChar = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (!inQuotes && (c == '"' || c == '\'')) {
                inQuotes = true;
                quoteChar = c;
            } else if (inQuotes && c == quoteChar && (i == 0 || line.charAt(i - 1) != '\\')) {
                inQuotes = false;
            } else if (!inQuotes && c == '#') {
                return -1;
            } else if (!inQuotes && c == ':' && (i + 1 == line.length() || line.charAt(i + 1) == ' ')) {
                return i;
            }
        }
        return -1;
    }

    private static int findInlineCommentIndex(String str) {
        boolean inQuotes = false;
        char quoteChar = 0;

        for (int i = 0; i < str.length(); i++) {
            char c = str.charAt(i);

            if (!inQuotes && (c == '"' || c == '\'')) {
                inQuotes = true;
                quoteChar = c;
            } else if (inQuotes && c == quoteChar && (i == 0 || str.charAt(i - 1) != '\\')) {
                inQuotes = false;
            } else if (!inQuotes && c == '#') {
                return i;
            }
        }

        return -1;
    }

    private static Map<String, Object> flattenConfig(FileConfiguration config) {
        Map<String, Object> result = new LinkedHashMap<>();
        flattenSection(config, "", result);
        return result;
    }

    private static void flattenSection(ConfigurationSection section, String prefix, Map<String, Object> result) {
        for (String key : section.getKeys(false)) {
            String fullKey = prefix.isEmpty() ? key : prefix + "." + key;
            Object value = section.get(key);

            if (value instanceof ConfigurationSection child) {
                flattenSection(child, fullKey, result);
            } else {
                result.put(fullKey, value);
            }
        }
    }

    private static String formatYamlValue(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof String str) {
            return "\"" + str
                .replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r") + "\"";
        }
        if (value instanceof Boolean || value instanceof Number) {
            return value.toString();
        }
        if (value instanceof List<?> list) {
            if (list.isEmpty()) {
                return "[]";
            }
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) sb.append(", ");
                sb.append(formatYamlValue(list.get(i)));
            }
            sb.append("]");
            return sb.toString();
        }
        return value.toString();
    }

    private String readDefaultConfig() {
        try (InputStream is = plugin.getResource("config.yml")) {
            if (is == null) {
                return null;
            }
            return new String(is.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Failed to read default config", e);
            return null;
        }
    }

    private void createBackup(File configFile, String suffix) {
        if (!configFile.exists()) {
            return;
        }

        try {
            String backupName = "config-backup-" + suffix + "-" + System.currentTimeMillis() + ".yml";
            File backupFile = new File(plugin.getDataFolder(), backupName);
            Files.copy(configFile.toPath(), backupFile.toPath());
            plugin.getLogger().info("Created config backup: " + backupName);
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Failed to create config backup", e);
        }
    }

    public static int getCurrentVersion() {
        return CURRENT_VERSION;
    }
}
