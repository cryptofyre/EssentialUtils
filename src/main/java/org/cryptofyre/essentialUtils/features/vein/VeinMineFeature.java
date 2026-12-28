package org.cryptofyre.essentialUtils.features.vein;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.cryptofyre.essentialUtils.EssentialUtils;
import org.cryptofyre.essentialUtils.features.Feature;
import org.cryptofyre.essentialUtils.util.BlockUtil;
import org.cryptofyre.essentialUtils.util.HarvestUtil;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * VeinMiner feature - mines connected ore veins including diagonal blocks.
 * Always active when using a pickaxe on ores.
 * Supports Fortune, Silk Touch, and Copper pickaxes via Paper's isPreferredTool API.
 */
public class VeinMineFeature implements Feature {
    private final EssentialUtils plugin;

    private static final Set<Material> ORES = EnumSet.noneOf(Material.class);

    static {
        for (Material m : Material.values()) {
            if (m.name().endsWith("_ORE") && m.isBlock()) {
                ORES.add(m);
            }
        }
        ORES.add(Material.ANCIENT_DEBRIS);
    }

    public VeinMineFeature(EssentialUtils plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "Vein Miner";
    }

    @Override
    public boolean canTrigger(Player p, Block origin) {
        return isOre(origin.getType());
    }

    @Override
    public Set<Block> collectTargets(Player p, Block origin) {
        int limit = plugin.cfg().veinMinerMaxOres();
        Material ore = origin.getType();
        ItemStack tool = p.getInventory().getItemInMainHand();

        if (!HarvestUtil.canHarvest(origin, tool)) {
            return Collections.emptySet();
        }

        World world = origin.getWorld();
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight();

        Set<Block> result = new LinkedHashSet<>();
        LongOpenHashSet visited = new LongOpenHashSet();
        Deque<Block> queue = new ArrayDeque<>();

        visited.add(BlockUtil.packPos(origin.getX(), origin.getY(), origin.getZ()));
        queue.add(origin);
        result.add(origin);

        // BFS using 26-neighbor search (3x3x3 cube, includes diagonals)
        while (!queue.isEmpty() && result.size() < limit) {
            Block b = queue.poll();
            int bx = b.getX();
            int by = b.getY();
            int bz = b.getZ();

            for (int dx = -1; dx <= 1; dx++) {
                int nx = bx + dx;
                for (int dz = -1; dz <= 1; dz++) {
                    int nz = bz + dz;
                    if (!BlockUtil.isAccessible(world, nx, nz)) continue;
                    for (int dy = -1; dy <= 1; dy++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        if (result.size() >= limit) break;
                        int ny = by + dy;
                        if (ny < minY || ny >= maxY) continue;

                        long key = BlockUtil.packPos(nx, ny, nz);
                        if (!visited.add(key)) continue;

                        Block n = world.getBlockAt(nx, ny, nz);
                        if (isSameOreType(ore, n.getType()) && HarvestUtil.canHarvest(n, tool)) {
                            result.add(n);
                            queue.add(n);
                        }
                    }
                }
            }
        }

        return result;
    }

    public static boolean isOre(Material m) {
        return ORES.contains(m);
    }

    /**
     * Check if two ore types match (accounting for deepslate variants).
     */
    public static boolean isSameOreType(Material ore1, Material ore2) {
        if (ore1 == ore2) return true;
        return normalizeOreName(ore1.name()).equals(normalizeOreName(ore2.name()));
    }

    private static String normalizeOreName(String name) {
        if (name.startsWith("DEEPSLATE_")) {
            return name.substring("DEEPSLATE_".length());
        }
        return name;
    }

    public static Set<Material> getAllOres() {
        return Collections.unmodifiableSet(ORES);
    }
}
