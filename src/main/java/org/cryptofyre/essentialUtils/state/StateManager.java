package org.cryptofyre.essentialUtils.state;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.cryptofyre.essentialUtils.util.LeafDropUtil;
import org.cryptofyre.essentialUtils.work.VeinMineResult;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Manages per-player state for EssentialUtils features.
 * Thread-safe for Folia (uses ConcurrentHashMap).
 */
public class StateManager {

    private final Map<UUID, PlayerState> states = new ConcurrentHashMap<>();
    private final Map<UUID, VeinMineResult> veinMineResults = new ConcurrentHashMap<>();
    private final Map<UUID, LeafDropUtil.TreeFellerResult> treeFellerResults = new ConcurrentHashMap<>();

    // ==================== STATE MANAGEMENT ====================

    public PlayerState get(Player p) {
        return states.getOrDefault(p.getUniqueId(), PlayerState.IDLE);
    }

    public void set(Player p, PlayerState s) {
        states.put(p.getUniqueId(), s);
    }

    public boolean isActive(Player p) {
        return get(p) == PlayerState.ACTIVE;
    }

    // ==================== VEINMINER RESULTS ====================

    public VeinMineResult startVeinMine(Player p, Location origin, Material oreType) {
        VeinMineResult result = new VeinMineResult(origin, oreType);
        veinMineResults.put(p.getUniqueId(), result);
        return result;
    }

    public VeinMineResult getVeinMineResult(Player p) {
        return veinMineResults.get(p.getUniqueId());
    }

    public VeinMineResult endVeinMine(Player p) {
        return veinMineResults.remove(p.getUniqueId());
    }

    // ==================== TREEFELLER RESULTS ====================

    public LeafDropUtil.TreeFellerResult startTreeFeller(Player p, Material logType, Location stumpLocation) {
        LeafDropUtil.TreeFellerResult result = new LeafDropUtil.TreeFellerResult(logType, stumpLocation);
        treeFellerResults.put(p.getUniqueId(), result);
        return result;
    }

    public LeafDropUtil.TreeFellerResult getTreeFellerResult(Player p) {
        return treeFellerResults.get(p.getUniqueId());
    }

    public LeafDropUtil.TreeFellerResult endTreeFeller(Player p) {
        return treeFellerResults.remove(p.getUniqueId());
    }

    // ==================== CLEANUP ====================

    public void reset(Player p) {
        UUID id = p.getUniqueId();
        states.remove(id);
        veinMineResults.remove(id);
        treeFellerResults.remove(id);
    }

    public void clear() {
        states.clear();
        veinMineResults.clear();
        treeFellerResults.clear();
    }
}
