package org.cryptofyre.essentialUtils.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.regex.Pattern;

/**
 * Centralized Adventure text formatting utility supporting MiniMessage tags
 * as well as legacy '&amp;' / '§' color codes (including hex).
 */
public final class TextUtil {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();

    private static final LegacyComponentSerializer LEGACY_AMPERSAND = LegacyComponentSerializer.builder()
        .character('&')
        .hexColors()
        .useUnusualXRepeatedCharacterHexFormat()
        .build();

    private static final LegacyComponentSerializer LEGACY_SECTION = LegacyComponentSerializer.builder()
        .character('§')
        .hexColors()
        .useUnusualXRepeatedCharacterHexFormat()
        .build();

    private static final Pattern LEGACY_AMP_PATTERN = Pattern.compile("&([0-9a-fk-orA-FK-OR]|#[0-9a-fA-F]{6}|x(&[0-9a-fA-F]){6})");

    private static final Component PREFIX = Component.text()
        .append(Component.text("[EssentialUtils] ", NamedTextColor.GOLD, TextDecoration.BOLD))
        .build();

    private static final Component CHUNK_PREFIX = Component.text()
        .append(Component.text("[Chunk Loader] ", NamedTextColor.GOLD, TextDecoration.BOLD))
        .build();

    private static final Component CHUNK_ADMIN_PREFIX = Component.text()
        .append(Component.text("[Chunk Admin] ", NamedTextColor.GOLD, TextDecoration.BOLD))
        .build();

    private TextUtil() {}

    /**
     * Parse a string into an Adventure Component.
     * Supports '§' legacy codes, '&amp;' legacy codes (with hex), and MiniMessage tags.
     */
    public static Component parse(String input) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        if (input.indexOf('§') >= 0) {
            return LEGACY_SECTION.deserialize(input);
        }
        boolean hasLegacyAmp = LEGACY_AMP_PATTERN.matcher(input).find();
        boolean hasMiniTag = input.indexOf('<') >= 0 && input.indexOf('>') > input.indexOf('<');
        if (hasMiniTag && !hasLegacyAmp) {
            return MINI_MESSAGE.deserialize(input);
        }
        if (hasLegacyAmp && !hasMiniTag) {
            return LEGACY_AMPERSAND.deserialize(input);
        }
        if (hasMiniTag) {
            // Mixed legacy & codes and MiniMessage tags: parse legacy first, re-serialize to MiniMessage
            Component legacy = LEGACY_AMPERSAND.deserialize(input);
            String mini = MINI_MESSAGE.serialize(legacy);
            return MINI_MESSAGE.deserialize(mini.replace("\\<", "<"));
        }
        return Component.text(input);
    }

    public static Component prefix() {
        return PREFIX;
    }

    public static Component chunkPrefix() {
        return CHUNK_PREFIX;
    }

    public static Component chunkAdminPrefix() {
        return CHUNK_ADMIN_PREFIX;
    }

    public static Component info(String message) {
        return PREFIX.append(Component.text(message, NamedTextColor.WHITE));
    }

    public static Component success(String message) {
        return PREFIX.append(Component.text(message, NamedTextColor.GREEN));
    }

    public static Component warn(String message) {
        return PREFIX.append(Component.text(message, NamedTextColor.YELLOW));
    }

    public static Component error(String message) {
        return PREFIX.append(Component.text(message, NamedTextColor.RED));
    }
}
