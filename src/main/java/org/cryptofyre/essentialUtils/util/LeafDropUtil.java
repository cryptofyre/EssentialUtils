package org.cryptofyre.essentialUtils.util;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Utility for calculating leaf drops (saplings, apples, sticks) based on vanilla Minecraft mechanics.
 * Uses ThreadLocalRandom for Folia thread safety.
 */
public final class LeafDropUtil {
    private LeafDropUtil() {}

    /**
     * Tree type enumeration for drop rate lookup.
     */
    public enum TreeType {
        OAK(0.05, 0.005),           // 5% sapling, 0.5% apple
        DARK_OAK(0.05, 0.005),      // 5% sapling, 0.5% apple
        BIRCH(0.05, 0.0),           // 5% sapling, no apples
        SPRUCE(0.05, 0.0),          // 5% sapling, no apples
        JUNGLE(0.025, 0.0),         // 2.5% sapling, no apples
        ACACIA(0.05, 0.0),          // 5% sapling, no apples
        MANGROVE(0.05, 0.0),        // 5% propagule, no apples
        CHERRY(0.05, 0.0),          // 5% sapling, no apples
        PALE_OAK(0.05, 0.0),        // 5% sapling, no apples
        AZALEA(0.05, 0.0),          // 5% azalea, no apples
        CRIMSON(0.0, 0.0),          // Nether stem - no sapling/apple drops
        WARPED(0.0, 0.0),           // Nether stem - no sapling/apple drops
        UNKNOWN(0.0, 0.0);          // Unknown - avoid dropping wrong saplings

        public final double saplingChance;
        public final double appleChance;

        TreeType(double saplingChance, double appleChance) {
            this.saplingChance = saplingChance;
            this.appleChance = appleChance;
        }
    }

    /**
     * Determine tree type from a leaf block material.
     */
    public static TreeType getTreeType(Material leaf) {
        String name = leaf.name();

        if (name.contains("DARK_OAK")) return TreeType.DARK_OAK;
        if (name.contains("PALE_OAK")) return TreeType.PALE_OAK;
        if (name.contains("OAK")) return TreeType.OAK;
        if (name.contains("BIRCH")) return TreeType.BIRCH;
        if (name.contains("SPRUCE")) return TreeType.SPRUCE;
        if (name.contains("JUNGLE")) return TreeType.JUNGLE;
        if (name.contains("ACACIA")) return TreeType.ACACIA;
        if (name.contains("MANGROVE")) return TreeType.MANGROVE;
        if (name.contains("CHERRY")) return TreeType.CHERRY;
        if (name.contains("AZALEA")) return TreeType.AZALEA;

        return TreeType.UNKNOWN;
    }

    /**
     * Determine tree type from a log or stem block material.
     */
    public static TreeType getTreeTypeFromLog(Material log) {
        String name = log.name().replace("STRIPPED_", "");

        if (name.contains("DARK_OAK")) return TreeType.DARK_OAK;
        if (name.contains("PALE_OAK")) return TreeType.PALE_OAK;
        if (name.contains("OAK")) return TreeType.OAK;
        if (name.contains("BIRCH")) return TreeType.BIRCH;
        if (name.contains("SPRUCE")) return TreeType.SPRUCE;
        if (name.contains("JUNGLE")) return TreeType.JUNGLE;
        if (name.contains("ACACIA")) return TreeType.ACACIA;
        if (name.contains("MANGROVE")) return TreeType.MANGROVE;
        if (name.contains("CHERRY")) return TreeType.CHERRY;
        if (name.contains("CRIMSON")) return TreeType.CRIMSON;
        if (name.contains("WARPED")) return TreeType.WARPED;

        return TreeType.UNKNOWN;
    }

    /**
     * Get the sapling material for a tree type, or null if this tree type has no sapling.
     */
    public static Material getSapling(TreeType type) {
        return switch (type) {
            case OAK -> Material.OAK_SAPLING;
            case DARK_OAK -> Material.DARK_OAK_SAPLING;
            case BIRCH -> Material.BIRCH_SAPLING;
            case SPRUCE -> Material.SPRUCE_SAPLING;
            case JUNGLE -> Material.JUNGLE_SAPLING;
            case ACACIA -> Material.ACACIA_SAPLING;
            case MANGROVE -> Material.MANGROVE_PROPAGULE;
            case CHERRY -> Material.CHERRY_SAPLING;
            case PALE_OAK -> Material.PALE_OAK_SAPLING;
            case AZALEA -> Material.AZALEA;
            case CRIMSON, WARPED, UNKNOWN -> null;
        };
    }

    /**
     * Get the sapling material for a log type, or null if none exists.
     */
    public static Material getSaplingForLog(Material log) {
        return getSapling(getTreeTypeFromLog(log));
    }

    /**
     * Calculate drops for a set of leaves.
     */
    public static List<ItemStack> calculateDropsForLeaves(Material leafType, int leafCount) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<ItemStack> drops = new ArrayList<>();
        TreeType type = getTreeType(leafType);

        int saplings = 0;
        int apples = 0;
        int sticks = 0;

        for (int i = 0; i < leafCount; i++) {
            if (type.saplingChance > 0 && random.nextDouble() < type.saplingChance) {
                saplings++;
            }
            if (type.appleChance > 0 && random.nextDouble() < type.appleChance) {
                apples++;
            }
            if (random.nextDouble() < 0.02) {
                sticks += 1 + random.nextInt(2);
            }
        }

        Material sapling = getSapling(type);
        if (saplings > 0 && sapling != null) {
            drops.add(new ItemStack(sapling, saplings));
        }
        if (apples > 0) {
            drops.add(new ItemStack(Material.APPLE, apples));
        }
        if (sticks > 0) {
            drops.add(new ItemStack(Material.STICK, sticks));
        }

        return drops;
    }

    /**
     * Result class for tracking tree feller drops and session context together.
     */
    public static class TreeFellerResult {
        private final Material logType;
        private final Location stumpLocation;

        public int logs = 0;
        public int leaves = 0;
        public int saplings = 0;
        public int apples = 0;
        public int sticks = 0;

        public TreeFellerResult(Material logType, Location stumpLocation) {
            this.logType = logType;
            this.stumpLocation = stumpLocation != null ? stumpLocation.clone() : null;
        }

        public Material getLogType() {
            return logType;
        }

        public Location getStumpLocation() {
            return stumpLocation;
        }

        public void addLeafDrops(TreeType type) {
            ThreadLocalRandom random = ThreadLocalRandom.current();
            leaves++;

            if (type.saplingChance > 0 && random.nextDouble() < type.saplingChance) {
                saplings++;
            }
            if (type.appleChance > 0 && random.nextDouble() < type.appleChance) {
                apples++;
            }
            if (random.nextDouble() < 0.02) {
                sticks += 1 + random.nextInt(2);
            }
        }

        public void addLog() {
            logs++;
        }

        public List<ItemStack> toItemStacks(TreeType type) {
            List<ItemStack> drops = new ArrayList<>();
            Material sapling = getSapling(type);
            if (saplings > 0 && sapling != null) {
                drops.add(new ItemStack(sapling, saplings));
            }
            if (apples > 0) {
                drops.add(new ItemStack(Material.APPLE, apples));
            }
            if (sticks > 0) {
                drops.add(new ItemStack(Material.STICK, sticks));
            }
            return drops;
        }
    }

    /**
     * Check if a material is a leaf block.
     */
    public static boolean isLeaf(Material m) {
        return Tag.LEAVES.isTagged(m);
    }
}
