package org.cryptofyre.essentialUtils.util;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.List;

/**
 * Spatial coordinate packing, chunk/region safety checks, and neighbor helpers.
 */
public final class BlockUtil {
    private BlockUtil() {}

    /**
     * Pack block coordinates into a single long (standard 26-bit X, 26-bit Z, 12-bit Y).
     * Avoids allocating Block/Location objects for visited-set tracking in BFS scans.
     */
    public static long packPos(int x, int y, int z) {
        return (((long) x & 0x3FFFFFFL) << 38)
            | (((long) z & 0x3FFFFFFL) << 12)
            | ((long) y & 0xFFFL);
    }

    /**
     * Check whether the chunk at block coordinates (x, z) is loaded AND owned by
     * the current ticking region (Folia-safe; prevents sync chunk loads and cross-region exceptions).
     */
    public static boolean isAccessible(World world, int x, int z) {
        int chunkX = x >> 4;
        int chunkZ = z >> 4;
        return world.isChunkLoaded(chunkX, chunkZ)
            && Bukkit.isOwnedByCurrentRegion(world, chunkX, chunkZ);
    }

    /**
     * All neighbors in a 3x3x3 cube around the block (including diagonals, excluding self).
     */
    public static List<Block> neighbors27(Block b) {
        List<Block> res = new ArrayList<>(26);
        World world = b.getWorld();
        int bx = b.getX();
        int by = b.getY();
        int bz = b.getZ();
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight();
        for (int dx = -1; dx <= 1; dx++) {
            int nx = bx + dx;
            for (int dz = -1; dz <= 1; dz++) {
                int nz = bz + dz;
                if (!isAccessible(world, nx, nz)) continue;
                for (int dy = -1; dy <= 1; dy++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    int ny = by + dy;
                    if (ny < minY || ny >= maxY) continue;
                    res.add(world.getBlockAt(nx, ny, nz));
                }
            }
        }
        return res;
    }
}
