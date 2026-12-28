package org.cryptofyre.essentialUtils.features.tree;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Player;
import org.cryptofyre.essentialUtils.EssentialUtils;
import org.cryptofyre.essentialUtils.features.Feature;
import org.cryptofyre.essentialUtils.util.BlockUtil;
import org.cryptofyre.essentialUtils.util.LeafDropUtil;
import org.cryptofyre.essentialUtils.util.Materials;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Tree Feller feature - breaks all logs and natural leaves of a tree.
 * Activated by crouching while breaking with an axe.
 *
 * Uses packed-long visited tracking (fastutil LongOpenHashSet) and Folia-safe
 * chunk/region boundary checks to avoid allocations, sync chunk loads, and
 * cross-region exceptions.
 */
public class TreeAssistFeature implements Feature {
    private final EssentialUtils plugin;

    private static final int LEAF_CHECK_RADIUS = 2;

    public TreeAssistFeature(EssentialUtils plugin) {
        this.plugin = plugin;
    }

    @Override
    public String name() {
        return "Tree Feller";
    }

    @Override
    public boolean canTrigger(Player p, Block origin) {
        return p.isSneaking() && Materials.isLog(origin.getType(), true);
    }

    @Override
    public Set<Block> collectTargets(Player p, Block origin) {
        int limit = plugin.cfg().treeFellerMaxBlocks();
        World world = origin.getWorld();
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight();

        // Start from the stump (lowest contiguous log)
        Block stump = findStump(origin);

        Set<Block> logs = new LinkedHashSet<>();
        LongOpenHashSet visitedLogs = new LongOpenHashSet();
        Deque<Block> logQueue = new ArrayDeque<>();

        long stumpPos = BlockUtil.packPos(stump.getX(), stump.getY(), stump.getZ());
        visitedLogs.add(stumpPos);
        logQueue.add(stump);
        logs.add(stump);

        // Collect all connected logs first (fixes tall-tree detection where origin has no nearby leaves)
        while (!logQueue.isEmpty() && logs.size() < limit) {
            Block b = logQueue.poll();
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
                        if (logs.size() >= limit) break;
                        int ny = by + dy;
                        if (ny < minY || ny >= maxY) continue;

                        long key = BlockUtil.packPos(nx, ny, nz);
                        if (!visitedLogs.add(key)) continue;

                        Block n = world.getBlockAt(nx, ny, nz);
                        if (Materials.isLog(n.getType(), true)) {
                            logs.add(n);
                            logQueue.add(n);
                        }
                    }
                }
            }
        }

        // Verify this is a natural tree by checking for natural leaves near ANY collected log
        if (!hasNaturalLeavesNearLogs(world, logs, LEAF_CHECK_RADIUS)) {
            return Collections.emptySet();
        }

        LeafDropUtil.TreeType treeType = LeafDropUtil.getTreeTypeFromLog(origin.getType());
        int maxLeafRadius = getLeafRadiusForTreeType(treeType);

        // Calculate trunk center consistently using block centers (+0.5)
        double centerX = 0;
        double centerZ = 0;
        for (Block log : logs) {
            centerX += log.getX() + 0.5;
            centerZ += log.getZ() + 0.5;
        }
        centerX /= logs.size();
        centerZ /= logs.size();

        Set<Block> leaves = new LinkedHashSet<>();
        LongOpenHashSet visitedLeaves = new LongOpenHashSet(visitedLogs);
        Deque<Block> leafQueue = new ArrayDeque<>();

        // Seed leaf BFS from natural leaves adjacent to logs
        for (Block log : logs) {
            if (logs.size() + leaves.size() >= limit) break;
            int bx = log.getX();
            int by = log.getY();
            int bz = log.getZ();

            for (int dx = -1; dx <= 1; dx++) {
                int nx = bx + dx;
                for (int dz = -1; dz <= 1; dz++) {
                    int nz = bz + dz;
                    if (!BlockUtil.isAccessible(world, nx, nz)) continue;
                    for (int dy = -1; dy <= 1; dy++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        if (logs.size() + leaves.size() >= limit) break;
                        int ny = by + dy;
                        if (ny < minY || ny >= maxY) continue;

                        if (!isWithinLeafRadius(nx, nz, centerX, centerZ, maxLeafRadius)) continue;
                        long key = BlockUtil.packPos(nx, ny, nz);
                        if (!visitedLeaves.add(key)) continue;

                        Block n = world.getBlockAt(nx, ny, nz);
                        if (isNaturalLeaf(n)) {
                            leaves.add(n);
                            leafQueue.add(n);
                        }
                    }
                }
            }
        }

        // BFS through connected natural leaves within horizontal radius
        while (!leafQueue.isEmpty() && logs.size() + leaves.size() < limit) {
            Block b = leafQueue.poll();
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
                        if (logs.size() + leaves.size() >= limit) break;
                        int ny = by + dy;
                        if (ny < minY || ny >= maxY) continue;

                        if (!isWithinLeafRadius(nx, nz, centerX, centerZ, maxLeafRadius)) continue;
                        long key = BlockUtil.packPos(nx, ny, nz);
                        if (!visitedLeaves.add(key)) continue;

                        Block n = world.getBlockAt(nx, ny, nz);
                        if (isNaturalLeaf(n)) {
                            leaves.add(n);
                            leafQueue.add(n);
                        }
                    }
                }
            }
        }

        Set<Block> result = new LinkedHashSet<>(logs.size() + leaves.size());
        result.addAll(logs);
        result.addAll(leaves);
        return result;
    }

    private int getLeafRadiusForTreeType(LeafDropUtil.TreeType type) {
        return switch (type) {
            case OAK, BIRCH, SPRUCE, CHERRY, PALE_OAK, AZALEA -> 4;
            case ACACIA, DARK_OAK -> 5;
            case JUNGLE -> 7;
            case MANGROVE -> 6;
            case CRIMSON, WARPED, UNKNOWN -> 4;
        };
    }

    private boolean isWithinLeafRadius(int blockX, int blockZ, double centerX, double centerZ, int maxRadius) {
        double dx = blockX + 0.5 - centerX;
        double dz = blockZ + 0.5 - centerZ;
        return dx * dx + dz * dz <= (double) maxRadius * maxRadius;
    }

    private Block findStump(Block start) {
        World world = start.getWorld();
        int minY = world.getMinHeight();
        Block cur = start;
        while (cur.getY() > minY) {
            Block below = world.getBlockAt(cur.getX(), cur.getY() - 1, cur.getZ());
            if (Materials.isLog(below.getType(), true)) {
                cur = below;
            } else {
                break;
            }
        }
        return cur;
    }

    private boolean hasNaturalLeavesNearLogs(World world, Set<Block> logs, int radius) {
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight();
        LongOpenHashSet checked = new LongOpenHashSet();

        for (Block log : logs) {
            int bx = log.getX();
            int by = log.getY();
            int bz = log.getZ();

            for (int dx = -radius; dx <= radius; dx++) {
                int nx = bx + dx;
                for (int dz = -radius; dz <= radius; dz++) {
                    int nz = bz + dz;
                    if (!BlockUtil.isAccessible(world, nx, nz)) continue;
                    for (int dy = -radius; dy <= radius; dy++) {
                        int ny = by + dy;
                        if (ny < minY || ny >= maxY) continue;
                        long key = BlockUtil.packPos(nx, ny, nz);
                        if (!checked.add(key)) continue;
                        if (isNaturalLeaf(world.getBlockAt(nx, ny, nz))) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    private boolean isNaturalLeaf(Block block) {
        Material type = block.getType();
        if (!Tag.LEAVES.isTagged(type)) {
            return false;
        }
        if (block.getBlockData() instanceof Leaves leaves) {
            return !leaves.isPersistent();
        }
        return false;
    }

    public static Material saplingForLog(Material log) {
        return LeafDropUtil.getSaplingForLog(log);
    }

    public static LeafDropUtil.TreeType getTreeType(Material log) {
        return LeafDropUtil.getTreeTypeFromLog(log);
    }
}
