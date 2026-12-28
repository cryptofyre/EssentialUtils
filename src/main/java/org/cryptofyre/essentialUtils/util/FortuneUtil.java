package org.cryptofyre.essentialUtils.util;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;

import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

/**
 * Utility for calculating Fortune enchantment effects on ore drops.
 * Follows vanilla Minecraft drop mechanics and uses ThreadLocalRandom for Folia thread safety.
 */
public final class FortuneUtil {
    private FortuneUtil() {}

    /**
     * Get the Fortune level from a tool without cloning ItemMeta.
     */
    public static int getFortuneLevel(ItemStack tool) {
        if (tool == null || tool.getType().isAir()) return 0;
        return tool.getEnchantmentLevel(Enchantment.FORTUNE);
    }

    /**
     * Check if tool has Silk Touch without cloning ItemMeta.
     */
    public static boolean hasSilkTouch(ItemStack tool) {
        if (tool == null || tool.getType().isAir()) return false;
        return tool.getEnchantmentLevel(Enchantment.SILK_TOUCH) > 0;
    }

    /**
     * Calculate the drop count for an ore based on Fortune level.
     */
    public static int calculateDropCount(Material ore, int fortuneLevel) {
        return calculateDropCount(ore, fortuneLevel, ThreadLocalRandom.current());
    }

    /**
     * Calculate the drop count for an ore using the provided RandomGenerator (for testing).
     *
     * Vanilla mechanics:
     * - Lapis (4-9), Copper (2-5), Nether Gold (2-6), Coal/Diamond/Emerald/Quartz/Iron/Gold (1):
     *   ore_drops formula: base * (max(0, nextInt(fortune + 2) - 1) + 1)
     * - Redstone (4-5):
     *   uniform_bonus_count formula: base + nextInt(fortune + 1)
     * - Ancient Debris: always 1 (not affected by Fortune).
     */
    public static int calculateDropCount(Material ore, int fortuneLevel, RandomGenerator rng) {
        String name = ore.name();

        if (name.equals("ANCIENT_DEBRIS")) {
            return 1;
        }

        if (name.contains("LAPIS")) {
            int base = 4 + rng.nextInt(6); // 4-9
            return applyOreBonus(base, fortuneLevel, rng);
        }

        if (name.contains("REDSTONE")) {
            int base = 4 + rng.nextInt(2); // 4-5
            return applyUniformBonus(base, fortuneLevel, rng);
        }

        if (name.contains("COPPER")) {
            int base = 2 + rng.nextInt(4); // 2-5
            return applyOreBonus(base, fortuneLevel, rng);
        }

        if (name.equals("NETHER_GOLD_ORE")) {
            int base = 2 + rng.nextInt(5); // 2-6
            return applyOreBonus(base, fortuneLevel, rng);
        }

        return applyOreBonus(1, fortuneLevel, rng);
    }

    /**
     * Vanilla {@code minecraft:ore_drops} formula:
     * With probability 2/(fortune+2), multiplier is 1; otherwise each of 2..fortune+1
     * has probability 1/(fortune+2). Average multiplier at Fortune III is 2.2x.
     */
    static int applyOreBonus(int baseCount, int fortuneLevel, RandomGenerator rng) {
        if (fortuneLevel <= 0) return baseCount;
        int i = rng.nextInt(fortuneLevel + 2) - 1;
        int bonus = Math.max(0, i);
        return baseCount * (bonus + 1);
    }

    /**
     * Vanilla {@code minecraft:uniform_bonus_count} formula (used by Redstone ore).
     */
    static int applyUniformBonus(int baseCount, int fortuneLevel, RandomGenerator rng) {
        if (fortuneLevel <= 0) return baseCount;
        return baseCount + rng.nextInt(fortuneLevel + 1);
    }

    /**
     * Get the XP amount dropped by an ore.
     */
    public static int getOreXP(Material ore) {
        return getOreXP(ore, ThreadLocalRandom.current());
    }

    public static int getOreXP(Material ore, RandomGenerator rng) {
        String name = ore.name();

        if (name.contains("COAL")) return rng.nextInt(3);           // 0-2
        if (name.contains("DIAMOND")) return 3 + rng.nextInt(5);    // 3-7
        if (name.contains("EMERALD")) return 3 + rng.nextInt(5);    // 3-7
        if (name.contains("LAPIS")) return 2 + rng.nextInt(4);      // 2-5
        if (name.contains("REDSTONE")) return 1 + rng.nextInt(5);   // 1-5
        if (name.contains("NETHER_QUARTZ")) return 2 + rng.nextInt(4); // 2-5
        if (name.equals("NETHER_GOLD_ORE")) return rng.nextInt(2);  // 0-1
        return 0;
    }

    /**
     * Get the drop material for an ore.
     */
    public static Material getOreDrop(Material ore) {
        String name = ore.name();

        if (name.contains("COAL")) return Material.COAL;
        if (name.contains("DIAMOND")) return Material.DIAMOND;
        if (name.contains("EMERALD")) return Material.EMERALD;
        if (name.contains("LAPIS")) return Material.LAPIS_LAZULI;
        if (name.contains("REDSTONE")) return Material.REDSTONE;
        if (name.contains("NETHER_QUARTZ")) return Material.QUARTZ;
        if (name.equals("NETHER_GOLD_ORE")) return Material.GOLD_NUGGET;
        if (name.contains("COPPER")) return Material.RAW_COPPER;
        if (name.contains("IRON")) return Material.RAW_IRON;
        if (name.contains("GOLD")) return Material.RAW_GOLD;
        if (name.equals("ANCIENT_DEBRIS")) return Material.ANCIENT_DEBRIS;

        return ore;
    }

    /**
     * Check if an ore drops raw materials requiring smelting.
     */
    public static boolean dropsRawMaterial(Material ore) {
        String name = ore.name();
        return name.contains("IRON")
            || (name.contains("GOLD") && !name.equals("NETHER_GOLD_ORE"))
            || name.contains("COPPER")
            || name.equals("ANCIENT_DEBRIS");
    }

    /**
     * Get a friendly display name for an ore.
     */
    public static String getOreFriendlyName(Material ore) {
        return toTitleCase(ore.name().replace("DEEPSLATE_", "").replace('_', ' '));
    }

    /**
     * Get a friendly display name for a drop material.
     */
    public static String getDropFriendlyName(Material drop) {
        return toTitleCase(drop.name().replace('_', ' '));
    }

    private static String toTitleCase(String input) {
        StringBuilder result = new StringBuilder(input.length());
        boolean capitalizeNext = true;
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (c == ' ') {
                result.append(' ');
                capitalizeNext = true;
            } else if (capitalizeNext) {
                result.append(Character.toUpperCase(c));
                capitalizeNext = false;
            } else {
                result.append(Character.toLowerCase(c));
            }
        }
        return result.toString().trim();
    }
}
