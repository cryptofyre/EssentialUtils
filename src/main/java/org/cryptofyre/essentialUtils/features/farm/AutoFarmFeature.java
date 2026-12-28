package org.cryptofyre.essentialUtils.features.farm;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Player;
import org.cryptofyre.essentialUtils.EssentialUtils;
import org.cryptofyre.essentialUtils.features.Feature;
import org.cryptofyre.essentialUtils.util.BlockUtil;

import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * AutoFarm feature - harvests mature crops in a radius when using a hoe.
 * Always active when using a hoe on mature crops.
 * Supports auto-replanting and Folia-safe chunk/region boundary checks.
 */
public class AutoFarmFeature implements Feature {
    private final EssentialUtils plugin;

    private static final Set<Material> REPLANTABLE_CROPS = EnumSet.of(
        Material.WHEAT,
        Material.CARROTS,
        Material.POTATOES,
        Material.BEETROOTS,
        Material.NETHER_WART
    );

    private static final Set<Material> ALL_CROPS = EnumSet.of(
        Material.WHEAT,
        Material.CARROTS,
        Material.POTATOES,
        Material.BEETROOTS,
        Material.NETHER_WART,
        Material.SWEET_BERRY_BUSH,
        Material.COCOA,
        Material.MELON,
        Material.PUMPKIN
    );

    public AutoFarmFeature(EssentialUtils plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "Auto Farm";
    }

    @Override
    public boolean canTrigger(Player p, Block origin) {
        return isCrop(origin.getType()) && isMature(origin);
    }

    @Override
    public Set<Block> collectTargets(Player p, Block origin) {
        int radius = plugin.cfg().autoFarmRadius();
        World world = origin.getWorld();
        int ox = origin.getX();
        int oy = origin.getY();
        int oz = origin.getZ();

        Set<Block> out = new LinkedHashSet<>();

        for (int dx = -radius; dx <= radius; dx++) {
            int nx = ox + dx;
            for (int dz = -radius; dz <= radius; dz++) {
                int nz = oz + dz;
                if (!BlockUtil.isAccessible(world, nx, nz)) continue;
                Block b = world.getBlockAt(nx, oy, nz);
                if (isCrop(b.getType()) && isMature(b)) {
                    out.add(b);
                }
            }
        }
        return out;
    }

    public static boolean isCrop(Material m) {
        return ALL_CROPS.contains(m);
    }

    public static boolean isMature(Block b) {
        Material type = b.getType();

        if (type == Material.SWEET_BERRY_BUSH) {
            if (b.getBlockData() instanceof Ageable age) {
                return age.getAge() >= 2;
            }
            return false;
        }

        if (b.getBlockData() instanceof Ageable age) {
            return age.getAge() >= age.getMaximumAge();
        }

        return type == Material.MELON || type == Material.PUMPKIN;
    }

    public static boolean canReplant(Material crop) {
        return REPLANTABLE_CROPS.contains(crop);
    }

    public static Material getSeed(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case NETHER_WART -> Material.NETHER_WART;
            default -> null;
        };
    }

    public static Material getCropBlock(Material seed) {
        return switch (seed) {
            case WHEAT_SEEDS -> Material.WHEAT;
            case CARROT -> Material.CARROTS;
            case POTATO -> Material.POTATOES;
            case BEETROOT_SEEDS -> Material.BEETROOTS;
            case NETHER_WART -> Material.NETHER_WART;
            default -> null;
        };
    }
}
