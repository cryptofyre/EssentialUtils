package org.cryptofyre.essentialUtils.work;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.cryptofyre.essentialUtils.EssentialUtils;
import org.cryptofyre.essentialUtils.config.PluginConfig;
import org.cryptofyre.essentialUtils.features.farm.AutoFarmFeature;
import org.cryptofyre.essentialUtils.features.vein.VeinMineFeature;
import org.cryptofyre.essentialUtils.indicator.ActionBarService;
import org.cryptofyre.essentialUtils.state.PlayerState;
import org.cryptofyre.essentialUtils.state.StateManager;
import org.cryptofyre.essentialUtils.util.FortuneUtil;
import org.cryptofyre.essentialUtils.util.LeafDropUtil;
import org.cryptofyre.essentialUtils.util.Materials;
import org.cryptofyre.essentialUtils.util.Protection;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Folia-safe work processing service.
 * Handles block breaking, item drops, XP spawning, modern durability handling, and replanting.
 */
public class WorkService {
    private final EssentialUtils plugin;
    private final StateManager states;
    private final ActionBarService actionBar;

    private final Map<UUID, WorkQueue> queues = new ConcurrentHashMap<>();
    private final Map<UUID, ScheduledTask> loops = new ConcurrentHashMap<>();

    public WorkService(EssentialUtils plugin, StateManager states, ActionBarService actionBar) {
        this.plugin = plugin;
        this.states = states;
        this.actionBar = actionBar;
    }

    private PluginConfig cfg() {
        return plugin.cfg();
    }

    public WorkQueue queue(Player p) {
        return queues.computeIfAbsent(p.getUniqueId(), k -> new WorkQueue());
    }

    public void ensureLoop(Player p) {
        loops.computeIfAbsent(p.getUniqueId(), id ->
            p.getScheduler().runAtFixedRate(plugin, task -> tickPlayer(p), null, 1L, 1L)
        );
    }

    public void stopLoop(Player p) {
        ScheduledTask t = loops.remove(p.getUniqueId());
        if (t != null) t.cancel();
        queues.remove(p.getUniqueId());
    }

    public void shutdown() {
        loops.values().forEach(ScheduledTask::cancel);
        loops.clear();
        queues.clear();
    }

    private void tickPlayer(Player p) {
        if (!p.isOnline()) {
            stopLoop(p);
            return;
        }

        WorkQueue q = queue(p);
        if (q.isEmpty()) {
            if (states.get(p) == PlayerState.ACTIVE) {
                finishProcessing(p);
            }
            return;
        }

        PluginConfig c = cfg();
        final int budget = c.blocksPerTick();
        int processed = 0;
        int guard = Math.max(64, q.size() * 2);

        for (int i = 0; i < guard && processed < budget; i++) {
            WorkItem wi = q.poll();
            if (wi == null) break;

            if (wi.cooldownTicks > 0) {
                wi.cooldownTicks--;
                q.add(wi);
                continue;
            }

            Block b = wi.block;

            if (c.requireChunkLoaded() && !b.getWorld().isChunkLoaded(b.getX() >> 4, b.getZ() >> 4)) {
                wi.cooldownTicks = 5;
                q.add(wi);
                continue;
            }

            // Folia safety: never read/mutate blocks owned by a different region thread
            if (!Bukkit.isOwnedByCurrentRegion(b)) {
                continue;
            }

            if (!Protection.canModify(wi.player, b)) {
                continue;
            }

            switch (wi.action) {
                case BREAK -> handleBreak(wi);
                case PLANT -> handlePlant(wi, q);
                case REPLANT -> handleReplant(wi, q);
            }

            processed++;
        }
    }

    private void handleBreak(WorkItem wi) {
        Block b = wi.block;
        Player p = wi.player;

        if (b.getType().isAir()) return;

        switch (wi.tag) {
            case TREE -> handleTreeBreak(wi);
            case VEIN -> handleVeinBreak(wi);
            case FARM -> handleFarmBreak(wi);
            default -> b.breakNaturally(p.getInventory().getItemInMainHand(), true);
        }
    }

    private void handleTreeBreak(WorkItem wi) {
        Block b = wi.block;
        Player p = wi.player;
        Material blockType = b.getType();
        LeafDropUtil.TreeFellerResult result = states.getTreeFellerResult(p);

        if (wi.isLeaf) {
            if (!Materials.isLeaf(blockType)) return;

            Material logType = result != null ? result.getLogType() : null;
            LeafDropUtil.TreeType treeType = logType != null
                ? LeafDropUtil.getTreeTypeFromLog(logType)
                : LeafDropUtil.TreeType.OAK;

            if (result != null) {
                result.addLeafDrops(treeType);
            }

            playBlockBreakEffect(b);
            b.setType(Material.AIR);
        } else {
            if (!Materials.isLog(blockType, true)) return;

            ItemStack tool = p.getInventory().getItemInMainHand();
            if (!Materials.isAxe(tool) || !canSafelyDamageTool(p, tool)) {
                return;
            }

            b.breakNaturally(tool, true);
            if (result != null) {
                result.addLog();
            }
            p.damageItemStack(EquipmentSlot.HAND, 1);
        }
    }

    private void handleVeinBreak(WorkItem wi) {
        Block b = wi.block;
        Player p = wi.player;
        Material oreType = b.getType();

        if (!VeinMineFeature.isOre(oreType)) return;

        ItemStack tool = p.getInventory().getItemInMainHand();
        if (!Materials.isPickaxe(tool) || !canSafelyDamageTool(p, tool)) {
            return;
        }

        PluginConfig c = cfg();
        VeinMineResult result = states.getVeinMineResult(p);
        boolean silkTouch = FortuneUtil.hasSilkTouch(tool);
        int fortuneLevel = FortuneUtil.getFortuneLevel(tool);

        playBlockBreakEffect(b);
        Location dropLoc = b.getLocation().add(0.5, 0.5, 0.5);

        if (silkTouch && c.veinMinerSilkTouchDropsOre()) {
            b.setType(Material.AIR);
            b.getWorld().dropItemNaturally(dropLoc, new ItemStack(oreType, 1));

            if (result != null) {
                result.addMinedBlock();
                result.addDrops(oreType, 1);
                result.setSilkTouch(true);
            }
        } else {
            Material dropType = FortuneUtil.getOreDrop(oreType);
            int appliedFortune = c.veinMinerFortuneEnabled() ? fortuneLevel : 0;
            int dropCount = FortuneUtil.calculateDropCount(oreType, appliedFortune);
            int xp = FortuneUtil.getOreXP(oreType);

            b.setType(Material.AIR);
            if (dropCount > 0) {
                b.getWorld().dropItemNaturally(dropLoc, new ItemStack(dropType, dropCount));
            }

            if (result != null) {
                result.addMinedBlock();
                result.addDrops(dropType, dropCount);
                result.addXP(xp);
                result.setFortuneLevel(appliedFortune);
            }
        }

        p.damageItemStack(EquipmentSlot.HAND, 1);
    }

    private void handleFarmBreak(WorkItem wi) {
        Block b = wi.block;
        Player p = wi.player;
        Material cropType = b.getType();

        if (!AutoFarmFeature.isCrop(cropType) || !AutoFarmFeature.isMature(b)) {
            return;
        }

        // Sweet berry bushes harvest berries and reset to age 1 instead of destroying the bush
        if (cropType == Material.SWEET_BERRY_BUSH && b.getBlockData() instanceof Ageable age) {
            int count = (age.getAge() >= 3 ? 2 : 1) + ThreadLocalRandom.current().nextInt(2);
            Location loc = b.getLocation().add(0.5, 0.5, 0.5);
            b.getWorld().dropItemNaturally(loc, new ItemStack(Material.SWEET_BERRIES, count));
            b.getWorld().playSound(loc, Sound.BLOCK_SWEET_BERRY_BUSH_PICK_BERRIES, SoundCategory.BLOCKS, 1.0f, 1.0f);
            age.setAge(1);
            b.setBlockData(age, true);
            return;
        }

        b.breakNaturally(p.getInventory().getItemInMainHand(), true);

        if (cfg().autoFarmReplant() && AutoFarmFeature.canReplant(cropType)) {
            queue(p).add(WorkItem.replantCrop(p, b, cropType));
        }
    }

    private void handlePlant(WorkItem wi, WorkQueue q) {
        if (wi.plantType == null) return;
        Block airPos = wi.block;

        if (airPos.getType().isAir()) {
            Block soil = airPos.getRelative(0, -1, 0);
            if (isValidTreeSoil(soil.getType())) {
                airPos.setType(wi.plantType, true);

                if (cfg().treeFellerParticles()) {
                    Location loc = airPos.getLocation().add(0.5, 0.5, 0.5);
                    airPos.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, loc, 10, 0.3, 0.3, 0.3, 0);
                }
                return;
            }
        }

        if (wi.retries > 0) {
            wi.retries--;
            wi.cooldownTicks = 5;
            q.add(wi);
        }
    }

    private void handleReplant(WorkItem wi, WorkQueue q) {
        Block pos = wi.block;

        if (pos.getType().isAir()) {
            Block soil = pos.getRelative(0, -1, 0);
            Material seed = AutoFarmFeature.getSeed(wi.plantType);
            Material seedCrop = seed != null ? AutoFarmFeature.getCropBlock(seed) : null;

            if (seedCrop != null && isValidFarmSoil(soil.getType(), wi.plantType)) {
                pos.setType(seedCrop, true);
                return;
            }
        }

        if (wi.retries > 0) {
            wi.retries--;
            wi.cooldownTicks = 2;
            q.add(wi);
        }
    }

    private void finishProcessing(Player p) {
        PluginConfig c = cfg();

        // Handle VeinMiner completion
        VeinMineResult veinResult = states.endVeinMine(p);
        if (veinResult != null && veinResult.hasData()) {
            if (veinResult.getTotalXP() > 0) {
                Location origin = veinResult.getOriginLocation();
                if (origin != null && origin.getWorld() != null) {
                    Location spawnLoc = origin.clone().add(0.5, 0.5, 0.5);
                    int totalXp = veinResult.getTotalXP();
                    runAtLocation(spawnLoc, () ->
                        spawnLoc.getWorld().spawn(spawnLoc, ExperienceOrb.class, orb -> orb.setExperience(totalXp))
                    );
                }
            }

            if (c.veinMinerShowSummary()) {
                String msg = formatVeinMinerSummary(c.veinMinerSummaryFormat(), veinResult);
                actionBar.showTimed(p, msg, c.veinMinerSummaryDuration());
            }
        }

        // Handle TreeFeller completion
        LeafDropUtil.TreeFellerResult treeResult = states.endTreeFeller(p);
        if (treeResult != null && treeResult.logs > 0) {
            Material logType = treeResult.getLogType();
            Location stumpLoc = treeResult.getStumpLocation();
            LeafDropUtil.TreeType treeType = logType != null
                ? LeafDropUtil.getTreeTypeFromLog(logType)
                : LeafDropUtil.TreeType.OAK;

            List<ItemStack> drops = treeResult.toItemStacks(treeType);
            if (!drops.isEmpty() && stumpLoc != null && stumpLoc.getWorld() != null) {
                Location dropLoc = stumpLoc.clone().add(0.5, 1.0, 0.5);
                runAtLocation(dropLoc, () -> {
                    for (ItemStack drop : drops) {
                        dropLoc.getWorld().dropItemNaturally(dropLoc, drop);
                    }
                });
            }

            if (c.treeFellerShowSummary()) {
                String msg = formatTreeFellerSummary(c.treeFellerSummaryFormat(), treeResult);
                actionBar.showTimed(p, msg, c.veinMinerSummaryDuration());
            }
        }

        states.set(p, PlayerState.IDLE);
        stopLoop(p);
    }

    private void runAtLocation(Location loc, Runnable action) {
        if (Bukkit.isOwnedByCurrentRegion(loc)) {
            action.run();
        } else {
            Bukkit.getRegionScheduler().execute(plugin, loc, action);
        }
    }

    private String formatVeinMinerSummary(String template, VeinMineResult result) {
        String oreName = FortuneUtil.getOreFriendlyName(result.getOreType());
        String dropName = FortuneUtil.getDropFriendlyName(result.getPrimaryDrop());
        String drops = result.getTotalDrops() + " " + dropName;

        return template
            .replace("{count}", String.valueOf(result.getBlocksMined()))
            .replace("{ore}", oreName)
            .replace("{drops}", drops)
            .replace("{mult}", result.getMultiplierString())
            .replace("{xp}", String.valueOf(result.getTotalXP()));
    }

    private String formatTreeFellerSummary(String template, LeafDropUtil.TreeFellerResult result) {
        return template
            .replace("{logs}", String.valueOf(result.logs))
            .replace("{saplings}", String.valueOf(result.saplings))
            .replace("{apples}", String.valueOf(result.apples))
            .replace("{sticks}", String.valueOf(result.sticks));
    }

    private boolean isValidTreeSoil(Material m) {
        return Tag.DIRT.isTagged(m)
            || m == Material.MUD
            || m == Material.MUDDY_MANGROVE_ROOTS;
    }

    private boolean isValidFarmSoil(Material soil, Material crop) {
        if (crop == Material.NETHER_WART) {
            return soil == Material.SOUL_SAND || soil == Material.SOUL_SOIL;
        }
        return soil == Material.FARMLAND;
    }

    /**
     * Play modern block break sound and particles before setting the block to air.
     */
    private void playBlockBreakEffect(Block b) {
        BlockData data = b.getBlockData();
        Location center = b.getLocation().add(0.5, 0.5, 0.5);
        b.getWorld().spawnParticle(Particle.BLOCK, center, 12, 0.3, 0.3, 0.3, 0.05, data);
        b.getWorld().playSound(center, data.getSoundGroup().getBreakSound(), SoundCategory.BLOCKS, 1.0f, 0.8f);
    }

    /**
     * Check whether the player's tool can safely absorb 1 durability point without breaking.
     * Uses Paper's Data Component API (MAX_DAMAGE / DAMAGE / UNBREAKABLE).
     */
    private boolean canSafelyDamageTool(Player p, ItemStack tool) {
        if (p.getGameMode() == GameMode.CREATIVE) {
            return true;
        }
        if (tool == null || tool.getType().isAir()) {
            return false;
        }
        if (tool.hasData(DataComponentTypes.UNBREAKABLE)) {
            return true;
        }
        Integer maxDamage = tool.getData(DataComponentTypes.MAX_DAMAGE);
        if (maxDamage == null || maxDamage <= 0) {
            return true;
        }
        Integer damage = tool.getData(DataComponentTypes.DAMAGE);
        int currentDamage = damage != null ? damage : 0;
        return currentDamage < maxDamage - 1;
    }
}
