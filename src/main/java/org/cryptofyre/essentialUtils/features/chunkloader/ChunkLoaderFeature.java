package org.cryptofyre.essentialUtils.features.chunkloader;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.cryptofyre.essentialUtils.EssentialUtils;
import org.cryptofyre.essentialUtils.config.PluginConfig;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Chunk Loader Feature - Keeps player-claimed farm chunks loaded.
 * Folia-compatible using RegionScheduler for plugin chunk tickets.
 *
 * Claims are persisted in plugins/EssentialUtils/chunks.yml using async atomic writes
 * (with automatic one-time migration from legacy config.yml chunkloader.claims).
 */
public class ChunkLoaderFeature {
    private static final String BYPASS_PERMISSION = "essentialutils.chunkloader.bypass";

    private final EssentialUtils plugin;
    private final Path chunksFile;
    private final Object saveLock = new Object();

    // Tracks claimed chunks per player (UUID -> Set of ChunkKey)
    private final Map<UUID, Set<ChunkKey>> playerChunks = new ConcurrentHashMap<>();

    // Atomic O(1) owner index (ChunkKey -> owner UUID)
    private final Map<ChunkKey, UUID> chunkOwners = new ConcurrentHashMap<>();

    // Scheduled task for periodic chunk validation
    private volatile ScheduledTask validationTask;

    public ChunkLoaderFeature(EssentialUtils plugin) {
        this.plugin = plugin;
        this.chunksFile = plugin.getDataFolder().toPath().resolve("chunks.yml");

        loadChunkClaims();
        startValidationLoop();
    }

    private PluginConfig cfg() {
        return plugin.cfg();
    }

    /**
     * Claim a chunk for a player (keeps it loaded).
     */
    public ClaimResult claimChunk(Player player, Chunk chunk) {
        if (!cfg().chunkLoaderEnabled()) {
            return ClaimResult.FEATURE_DISABLED;
        }

        UUID playerId = player.getUniqueId();
        ChunkKey key = new ChunkKey(chunk);

        UUID existingOwner = chunkOwners.get(key);
        if (existingOwner != null) {
            return existingOwner.equals(playerId)
                ? ClaimResult.ALREADY_CLAIMED
                : ClaimResult.CLAIMED_BY_OTHER;
        }

        Set<ChunkKey> owned = playerChunks.computeIfAbsent(playerId, k -> ConcurrentHashMap.newKeySet());

        // Enforce limit unless player has bypass permission
        boolean hasBypass = player.hasPermission(BYPASS_PERMISSION);
        int maxChunks = cfg().chunkLoaderMaxChunksPerPlayer();
        if (!hasBypass && owned.size() >= maxChunks) {
            return ClaimResult.AT_LIMIT;
        }

        // Atomic ownership claim to prevent TOCTOU races across Folia regions
        UUID raced = chunkOwners.putIfAbsent(key, playerId);
        if (raced != null) {
            return raced.equals(playerId)
                ? ClaimResult.ALREADY_CLAIMED
                : ClaimResult.CLAIMED_BY_OTHER;
        }

        owned.add(key);
        addChunkTicket(key);
        saveChunkClaimsAsync();

        return ClaimResult.SUCCESS;
    }

    /**
     * Unclaim a chunk for a player.
     */
    public boolean unclaimChunk(Player player, Chunk chunk) {
        UUID playerId = player.getUniqueId();
        ChunkKey key = new ChunkKey(chunk);

        if (!chunkOwners.remove(key, playerId)) {
            return false;
        }

        Set<ChunkKey> owned = playerChunks.get(playerId);
        if (owned != null) {
            owned.remove(key);
            if (owned.isEmpty()) {
                playerChunks.remove(playerId, owned);
            }
        }

        removeChunkTicket(key);
        saveChunkClaimsAsync();
        return true;
    }

    public boolean isClaimedBy(Player player, Chunk chunk) {
        return player.getUniqueId().equals(chunkOwners.get(new ChunkKey(chunk)));
    }

    public boolean isClaimed(Chunk chunk) {
        return chunkOwners.containsKey(new ChunkKey(chunk));
    }

    public int getClaimedCount(Player player) {
        Set<ChunkKey> owned = playerChunks.get(player.getUniqueId());
        return owned != null ? owned.size() : 0;
    }

    public int getMaxChunks() {
        return cfg().chunkLoaderMaxChunksPerPlayer();
    }

    public Set<ChunkKey> getPlayerChunks(UUID playerId) {
        Set<ChunkKey> owned = playerChunks.get(playerId);
        return owned != null ? Collections.unmodifiableSet(owned) : Collections.emptySet();
    }

    public int getTotalLoadedChunks() {
        return chunkOwners.size();
    }

    public Map<UUID, Set<ChunkKey>> getAllPlayerChunks() {
        return Collections.unmodifiableMap(playerChunks);
    }

    public UUID getChunkOwner(ChunkKey key) {
        return chunkOwners.get(key);
    }

    /**
     * Admin unclaim - removes a chunk from any player's claims.
     */
    public boolean adminUnclaimChunk(ChunkKey key) {
        UUID owner = chunkOwners.remove(key);
        if (owner == null) {
            return false;
        }

        Set<ChunkKey> owned = playerChunks.get(owner);
        if (owned != null) {
            owned.remove(key);
            if (owned.isEmpty()) {
                playerChunks.remove(owner, owned);
            }
        }

        removeChunkTicket(key);
        saveChunkClaimsAsync();
        return true;
    }

    /**
     * Reload the chunk loader service after config changes or enable/disable toggles.
     */
    public void reload() {
        ScheduledTask existing = validationTask;
        if (existing != null) {
            existing.cancel();
            validationTask = null;
        }

        if (cfg().chunkLoaderEnabled()) {
            reapplyAllTickets();
            startValidationLoop();
        } else {
            for (World world : plugin.getServer().getWorlds()) {
                world.removePluginChunkTickets(plugin);
            }
        }
    }

    /**
     * Add a plugin chunk ticket on the chunk's owning region thread.
     */
    private void addChunkTicket(ChunkKey key) {
        World world = plugin.getServer().getWorld(key.worldName());
        if (world == null) return;

        Bukkit.getRegionScheduler().execute(plugin, world, key.x(), key.z(), () -> {
            if (!chunkOwners.containsKey(key) || !cfg().chunkLoaderEnabled()) return;
            world.addPluginChunkTicket(key.x(), key.z(), plugin);
        });
    }

    /**
     * Remove a plugin chunk ticket on the chunk's owning region thread.
     */
    private void removeChunkTicket(ChunkKey key) {
        World world = plugin.getServer().getWorld(key.worldName());
        if (world == null) return;

        Bukkit.getRegionScheduler().execute(plugin, world, key.x(), key.z(), () ->
            world.removePluginChunkTicket(key.x(), key.z(), plugin)
        );
    }

    public void reapplyAllTickets() {
        for (ChunkKey key : chunkOwners.keySet()) {
            addChunkTicket(key);
        }
    }

    private void startValidationLoop() {
        if (!cfg().chunkLoaderEnabled()) return;

        long intervalTicks = cfg().chunkLoaderValidationInterval() * 20L;

        validationTask = plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(
            plugin,
            task -> validateChunks(),
            intervalTicks,
            intervalTicks
        );
    }

    private void validateChunks() {
        if (!cfg().chunkLoaderEnabled()) return;

        for (ChunkKey key : chunkOwners.keySet()) {
            World world = plugin.getServer().getWorld(key.worldName());
            if (world == null) continue;

            Bukkit.getRegionScheduler().execute(plugin, world, key.x(), key.z(), () -> {
                if (!chunkOwners.containsKey(key) || !cfg().chunkLoaderEnabled()) return;
                if (!world.isChunkLoaded(key.x(), key.z())) {
                    world.addPluginChunkTicket(key.x(), key.z(), plugin);
                }
            });
        }
    }

    private void loadChunkClaims() {
        ConfigurationSection section = null;
        boolean migratedFromConfig = false;

        if (Files.exists(chunksFile)) {
            YamlConfiguration data = YamlConfiguration.loadConfiguration(chunksFile.toFile());
            section = data.getConfigurationSection("claims");
        } else {
            // One-time migration from legacy config.yml storage
            ConfigurationSection legacy = plugin.getConfig().getConfigurationSection("chunkloader.claims");
            if (legacy != null) {
                section = legacy;
                migratedFromConfig = true;
            }
        }

        if (section != null) {
            for (String uuidStr : section.getKeys(false)) {
                try {
                    UUID playerId = UUID.fromString(uuidStr);
                    List<String> chunkStrings = section.getStringList(uuidStr);

                    Set<ChunkKey> chunks = ConcurrentHashMap.newKeySet();
                    for (String chunkStr : chunkStrings) {
                        ChunkKey key = ChunkKey.fromString(chunkStr);
                        if (key != null && chunkOwners.putIfAbsent(key, playerId) == null) {
                            chunks.add(key);
                        }
                    }

                    if (!chunks.isEmpty()) {
                        playerChunks.put(playerId, chunks);
                    }
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Invalid UUID in chunk claims: " + uuidStr);
                }
            }
        }

        if (migratedFromConfig) {
            saveChunkClaimsSync();
            plugin.getConfig().set("chunkloader.claims", null);
            plugin.saveConfig();
            plugin.getLogger().info("Migrated " + chunkOwners.size() + " chunk claims from config.yml to chunks.yml.");
        }

        if (cfg().chunkLoaderEnabled() && !chunkOwners.isEmpty()) {
            plugin.getServer().getGlobalRegionScheduler().runDelayed(plugin, task -> {
                reapplyAllTickets();
                plugin.getLogger().info("Loaded " + chunkOwners.size() + " chunk claims.");
            }, 20L);
        }
    }

    private String snapshotClaimsYaml() {
        YamlConfiguration data = new YamlConfiguration();
        for (Map.Entry<UUID, Set<ChunkKey>> entry : playerChunks.entrySet()) {
            Set<ChunkKey> chunks = entry.getValue();
            if (chunks.isEmpty()) continue;
            List<String> chunkStrings = new ArrayList<>(chunks.size());
            for (ChunkKey key : chunks) {
                chunkStrings.add(key.toString());
            }
            data.set("claims." + entry.getKey(), chunkStrings);
        }
        return data.saveToString();
    }

    private void writeYamlAtomic(String yaml) {
        synchronized (saveLock) {
            try {
                Path parent = chunksFile.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Path tmp = chunksFile.resolveSibling(chunksFile.getFileName() + ".tmp");
                Files.writeString(tmp, yaml, StandardCharsets.UTF_8);
                try {
                    Files.move(tmp, chunksFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, chunksFile, StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to save chunk claims to chunks.yml", e);
            }
        }
    }

    private void saveChunkClaimsAsync() {
        String snapshot = snapshotClaimsYaml();
        Bukkit.getAsyncScheduler().runNow(plugin, task -> writeYamlAtomic(snapshot));
    }

    private void saveChunkClaimsSync() {
        writeYamlAtomic(snapshotClaimsYaml());
    }

    public void shutdown() {
        ScheduledTask existing = validationTask;
        if (existing != null) {
            existing.cancel();
            validationTask = null;
        }

        // Remove all plugin chunk tickets synchronously (safe during onDisable without scheduling)
        for (World world : plugin.getServer().getWorlds()) {
            world.removePluginChunkTickets(plugin);
        }

        saveChunkClaimsSync();
    }

    // ==================== RESULT ENUM ====================

    public enum ClaimResult {
        SUCCESS("&aChunk claimed successfully!"),
        ALREADY_CLAIMED("&eYou already own this chunk."),
        CLAIMED_BY_OTHER("&cThis chunk is owned by another player."),
        AT_LIMIT("&cYou've reached your chunk limit!"),
        FEATURE_DISABLED("&cChunk loader is disabled.");

        private final String message;

        ClaimResult(String message) {
            this.message = message;
        }

        public String getMessage() {
            return message;
        }

        public boolean isSuccess() {
            return this == SUCCESS;
        }
    }

    // ==================== CHUNK KEY RECORD ====================

    /**
     * Immutable key for identifying a chunk across server restarts.
     */
    public record ChunkKey(String worldName, int x, int z) {

        public ChunkKey(Chunk chunk) {
            this(chunk.getWorld().getName(), chunk.getX(), chunk.getZ());
        }

        public ChunkKey(Location loc) {
            this(loc.getWorld().getName(), loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
        }

        @Override
        public String toString() {
            return worldName + ":" + x + ":" + z;
        }

        public static ChunkKey fromString(String str) {
            if (str == null || str.isEmpty()) return null;
            int lastColon = str.lastIndexOf(':');
            if (lastColon <= 0) return null;
            int secondLastColon = str.lastIndexOf(':', lastColon - 1);
            if (secondLastColon <= 0) return null;

            String worldName = str.substring(0, secondLastColon);
            if (worldName.isEmpty()) return null;

            try {
                int x = Integer.parseInt(str.substring(secondLastColon + 1, lastColon));
                int z = Integer.parseInt(str.substring(lastColon + 1));
                return new ChunkKey(worldName, x, z);
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }
}
