package org.cryptofyre.essentialUtils.listener;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.ItemStack;
import org.cryptofyre.essentialUtils.EssentialUtils;
import org.cryptofyre.essentialUtils.config.PluginConfig;
import org.cryptofyre.essentialUtils.features.chunkloader.ChunkLoaderFeature;
import org.cryptofyre.essentialUtils.features.farm.AutoFarmFeature;
import org.cryptofyre.essentialUtils.features.tree.TreeAssistFeature;
import org.cryptofyre.essentialUtils.features.vein.VeinMineFeature;
import org.cryptofyre.essentialUtils.indicator.ActionBarService;
import org.cryptofyre.essentialUtils.indicator.TabMenuService;
import org.cryptofyre.essentialUtils.state.PlayerState;
import org.cryptofyre.essentialUtils.state.StateManager;
import org.cryptofyre.essentialUtils.util.Materials;
import org.cryptofyre.essentialUtils.work.WorkItem;
import org.cryptofyre.essentialUtils.work.WorkService;

import java.util.Set;

/**
 * Handles feature activation based on tool usage, sneaking, and permissions.
 *
 * Activation rules:
 * - Tree Feller: Crouch + break log with axe (essentialutils.treefeller)
 * - VeinMiner: Break ore with pickaxe (essentialutils.veinminer)
 * - AutoFarm: Break mature crop with hoe (essentialutils.autofarm)
 * - Chunk Loader: Crouch + break crop with hoe to claim chunk (essentialutils.chunkloader)
 */
public class ActivationListener implements Listener {
    private static final String PERM_USE = "essentialutils.use";
    private static final String PERM_TREEFELLER = "essentialutils.treefeller";
    private static final String PERM_VEINMINER = "essentialutils.veinminer";
    private static final String PERM_AUTOFARM = "essentialutils.autofarm";
    private static final String PERM_CHUNKLOADER = "essentialutils.chunkloader";

    private final EssentialUtils plugin;
    private final StateManager states;
    private final WorkService work;
    private final ActionBarService actionBar;
    private final ChunkLoaderFeature chunkLoader;
    private final TabMenuService tabMenu;

    private final TreeAssistFeature tree;
    private final VeinMineFeature vein;
    private final AutoFarmFeature farm;

    public ActivationListener(
        EssentialUtils plugin,
        StateManager states,
        WorkService work,
        ActionBarService actionBar,
        ChunkLoaderFeature chunkLoader,
        TabMenuService tabMenu
    ) {
        this.plugin = plugin;
        this.states = states;
        this.work = work;
        this.actionBar = actionBar;
        this.chunkLoader = chunkLoader;
        this.tabMenu = tabMenu;

        this.tree = new TreeAssistFeature(plugin);
        this.vein = new VeinMineFeature(plugin);
        this.farm = new AutoFarmFeature(plugin);
    }

    private PluginConfig cfg() {
        return plugin.cfg();
    }

    // ==================== PLAYER JOIN/QUIT ====================

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();

        if (tabMenu != null) {
            tabMenu.onPlayerJoin(p);
        }

        if (plugin.updateChecker() != null) {
            p.getScheduler().runDelayed(plugin, task -> {
                var checker = plugin.updateChecker();
                if (checker != null) {
                    checker.notifyPlayer(p);
                }
            }, null, 40L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player p = e.getPlayer();
        actionBar.cleanup(p);
        work.stopLoop(p);
        states.reset(p);
    }

    // ==================== SNEAK & HOTBAR HANDLING (Tree Feller Indicator) ====================

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent e) {
        Player p = e.getPlayer();
        updateTreeFellerIndicator(p, e.isSneaking(), p.getInventory().getItemInMainHand());
    }

    @EventHandler(ignoreCancelled = true)
    public void onItemHeld(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        if (!p.isSneaking() && !actionBar.hasPersistent(p)) {
            return;
        }
        ItemStack newHand = p.getInventory().getItem(e.getNewSlot());
        updateTreeFellerIndicator(p, p.isSneaking(), newHand);
    }

    private void updateTreeFellerIndicator(Player p, boolean sneaking, ItemStack hand) {
        PluginConfig c = cfg();
        boolean shouldShow = sneaking
            && c.treeFellerEnabled()
            && c.treeFellerShowIndicator()
            && p.hasPermission(PERM_USE)
            && p.hasPermission(PERM_TREEFELLER)
            && Materials.isAxe(hand);

        if (shouldShow) {
            if (!actionBar.hasPersistent(p)) {
                actionBar.showPersistent(p, c.treeFellerActiveMessage());
            }
        } else if (actionBar.hasPersistent(p)) {
            actionBar.clearPersistent(p);
        }
    }

    // ==================== BLOCK BREAK HANDLING ====================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!p.hasPermission(PERM_USE)) {
            return;
        }

        Block b = e.getBlock();
        ItemStack hand = p.getInventory().getItemInMainHand();
        PluginConfig c = cfg();

        if (states.isActive(p)) {
            if (c.treeFellerEnabled()
                && p.hasPermission(PERM_TREEFELLER)
                && p.isSneaking()
                && Materials.isAxe(hand)
                && tree.canTrigger(p, b)) {
                handleTreeFeller(p, b, e, false);
            }
            return;
        }

        if (c.treeFellerEnabled()
            && p.hasPermission(PERM_TREEFELLER)
            && p.isSneaking()
            && Materials.isAxe(hand)
            && tree.canTrigger(p, b)) {
            handleTreeFeller(p, b, e, true);
            return;
        }

        if (c.veinMinerEnabled()
            && p.hasPermission(PERM_VEINMINER)
            && Materials.isPickaxe(hand)
            && vein.canTrigger(p, b)) {
            handleVeinMiner(p, b, e);
            return;
        }

        if (c.autoFarmEnabled()
            && p.hasPermission(PERM_AUTOFARM)
            && Materials.isHoe(hand)
            && farm.canTrigger(p, b)) {
            if (p.isSneaking()
                && c.chunkLoaderEnabled()
                && c.chunkLoaderClaimOnFarm()
                && p.hasPermission(PERM_CHUNKLOADER)) {
                handleChunkClaim(p, b);
            }
            handleAutoFarm(p, b, e);
        }
    }

    // ==================== FEATURE HANDLERS ====================

    private void handleTreeFeller(Player p, Block origin, BlockBreakEvent e, boolean initSession) {
        Set<Block> targets = tree.collectTargets(p, origin);
        if (targets.isEmpty()) {
            return;
        }

        e.setCancelled(true);

        Block stump = findStump(targets);
        Material logType = origin.getType();
        Location stumpLocation = stump != null ? stump.getLocation() : origin.getLocation();

        if (initSession) {
            states.startTreeFeller(p, logType, stumpLocation);
            states.set(p, PlayerState.ACTIVE);
            actionBar.clearPersistent(p);
        }

        int logCount = queueTreeBlocks(p, targets);

        // Queue sapling replant directly into the work queue so it is never dropped by stopLoop()
        if (cfg().treeFellerReplant() && stump != null) {
            Material sapling = TreeAssistFeature.saplingForLog(logType);
            if (sapling != null) {
                WorkItem plant = WorkItem.plantSapling(p, stump, sapling, 10);
                plant.cooldownTicks = Math.max(5, logCount);
                work.queue(p).add(plant);
            }
        }

        work.ensureLoop(p);
    }

    private int queueTreeBlocks(Player p, Set<Block> targets) {
        int idx = 0;
        int logCount = 0;
        for (Block tb : targets) {
            if (Materials.isLeaf(tb.getType())) {
                work.queue(p).add(WorkItem.breakLeaf(p, tb, idx));
            } else {
                work.queue(p).add(WorkItem.breakLog(p, tb, idx));
                logCount++;
            }
            idx++;
        }
        return logCount;
    }

    private void handleVeinMiner(Player p, Block origin, BlockBreakEvent e) {
        Set<Block> targets = vein.collectTargets(p, origin);
        if (targets.size() <= 1) {
            return;
        }

        e.setCancelled(true);

        states.startVeinMine(p, origin.getLocation(), origin.getType());
        states.set(p, PlayerState.ACTIVE);

        int idx = 0;
        for (Block ore : targets) {
            work.queue(p).add(WorkItem.breakOre(p, ore, idx / 4));
            idx++;
        }

        work.ensureLoop(p);
    }

    private void handleAutoFarm(Player p, Block origin, BlockBreakEvent e) {
        Set<Block> targets = farm.collectTargets(p, origin);
        if (targets.size() <= 1) {
            return;
        }

        e.setCancelled(true);
        states.set(p, PlayerState.ACTIVE);

        for (Block crop : targets) {
            work.queue(p).add(WorkItem.breakCrop(p, crop));
        }

        work.ensureLoop(p);
    }

    private void handleChunkClaim(Player p, Block origin) {
        if (chunkLoader == null) return;

        ChunkLoaderFeature.ClaimResult result = chunkLoader.claimChunk(p, origin.getChunk());
        PluginConfig c = cfg();

        if (c.chunkLoaderShowClaimMessage()) {
            if (result.isSuccess()) {
                int current = chunkLoader.getClaimedCount(p);
                int max = chunkLoader.getMaxChunks();
                String msg = c.chunkLoaderClaimMessage()
                    .replace("{current}", String.valueOf(current))
                    .replace("{max}", String.valueOf(max));
                actionBar.showTimed(p, msg, 60);
            } else if (result == ChunkLoaderFeature.ClaimResult.AT_LIMIT) {
                actionBar.showTimed(p, result.getMessage(), 40);
            }
        }
    }

    private Block findStump(Set<Block> blocks) {
        Block best = null;
        int bestY = Integer.MAX_VALUE;

        for (Block b : blocks) {
            if (Materials.isLog(b.getType(), true) && b.getY() < bestY) {
                bestY = b.getY();
                best = b;
            }
        }
        return best;
    }
}
