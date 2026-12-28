package org.cryptofyre.essentialUtils.config;

import org.bukkit.configuration.file.FileConfiguration;

/**
 * Configuration wrapper for EssentialUtils.
 * Handles module settings, actionbar customization, and performance tuning.
 * All numeric values are clamped to safe minimums to prevent misconfiguration crashes.
 */
public class PluginConfig {
    private final FileConfiguration c;

    public PluginConfig(FileConfiguration c) {
        this.c = c;
    }

    // ==================== MODULES ====================

    // Tree Feller
    public boolean treeFellerEnabled() {
        return c.getBoolean("modules.treeFeller.enabled", true);
    }
    public void setTreeFellerEnabled(boolean enabled) {
        c.set("modules.treeFeller.enabled", enabled);
    }
    public int treeFellerMaxBlocks() {
        return Math.max(1, c.getInt("modules.treeFeller.maxBlocks", 200));
    }
    public boolean treeFellerReplant() {
        return c.getBoolean("modules.treeFeller.replantSaplings", true);
    }
    public boolean treeFellerParticles() {
        return c.getBoolean("modules.treeFeller.particleEffects", true);
    }

    // Vein Miner
    public boolean veinMinerEnabled() {
        return c.getBoolean("modules.veinMiner.enabled", true);
    }
    public void setVeinMinerEnabled(boolean enabled) {
        c.set("modules.veinMiner.enabled", enabled);
    }
    public int veinMinerMaxOres() {
        return Math.max(1, c.getInt("modules.veinMiner.maxOres", 64));
    }
    public boolean veinMinerFortuneEnabled() {
        return c.getBoolean("modules.veinMiner.fortuneEnabled", true);
    }
    public boolean veinMinerSilkTouchDropsOre() {
        return c.getBoolean("modules.veinMiner.silkTouchDropsOre", true);
    }

    // Auto Farm
    public boolean autoFarmEnabled() {
        return c.getBoolean("modules.autoFarm.enabled", true);
    }
    public void setAutoFarmEnabled(boolean enabled) {
        c.set("modules.autoFarm.enabled", enabled);
    }
    public int autoFarmRadius() {
        return Math.max(0, c.getInt("modules.autoFarm.radius", 4));
    }
    public boolean autoFarmReplant() {
        return c.getBoolean("modules.autoFarm.autoReplant", true);
    }

    // Chunk Loader
    public boolean chunkLoaderEnabled() {
        return c.getBoolean("modules.chunkLoader.enabled", true);
    }
    public void setChunkLoaderEnabled(boolean enabled) {
        c.set("modules.chunkLoader.enabled", enabled);
    }
    public int chunkLoaderMaxChunksPerPlayer() {
        return Math.max(0, c.getInt("modules.chunkLoader.maxChunksPerPlayer", 9));
    }
    public int chunkLoaderValidationInterval() {
        return Math.max(10, c.getInt("modules.chunkLoader.validationInterval", 300));
    }
    public boolean chunkLoaderClaimOnFarm() {
        return c.getBoolean("modules.chunkLoader.claimOnFarm", true);
    }

    // Radio (PlasmoVoice bridge)
    public boolean radioEnabled() {
        return c.getBoolean("modules.radio.enabled", false);
    }
    public String radioBindHost() {
        return c.getString("modules.radio.bindHost", "127.0.0.1");
    }
    public int radioPort() {
        int port = c.getInt("modules.radio.port", 24455);
        return (port < 1 || port > 65535) ? 24455 : port;
    }
    public String radioAuthToken() {
        return c.getString("modules.radio.authToken", "");
    }
    public String radioSourceLineName() {
        return c.getString("modules.radio.sourceLineName", "cider-radio");
    }
    public String radioDisplayName() {
        return c.getString("modules.radio.displayName", "Cider Radio");
    }
    public double radioDefaultVolume() {
        return Math.max(0.0, Math.min(1.0, c.getDouble("modules.radio.defaultVolume", 0.6)));
    }
    public boolean radioStereo() {
        return c.getBoolean("modules.radio.stereo", true);
    }
    public boolean radioAnnounceInActionBar() {
        return c.getBoolean("modules.radio.announceTrackInActionBar", true);
    }

    // ==================== ACTIONBAR ====================

    // Tree Feller ActionBar
    public boolean treeFellerShowIndicator() {
        return c.getBoolean("actionbar.treeFeller.showActiveIndicator", true);
    }
    public String treeFellerActiveMessage() {
        return c.getString("actionbar.treeFeller.activeMessage", "&a⚒ Tree Feller Active");
    }
    public boolean treeFellerShowSummary() {
        return c.getBoolean("actionbar.treeFeller.showSummary", true);
    }
    public String treeFellerSummaryFormat() {
        return c.getString("actionbar.treeFeller.summaryFormat",
            "&a🌳 &f{logs} logs &7| &f{saplings} saplings &7| &f{apples} apples");
    }

    // Vein Miner ActionBar
    public boolean veinMinerShowSummary() {
        return c.getBoolean("actionbar.veinMiner.showSummary", true);
    }
    public int veinMinerSummaryDuration() {
        return Math.max(1, c.getInt("actionbar.veinMiner.summaryDuration", 40));
    }
    public String veinMinerSummaryFormat() {
        return c.getString("actionbar.veinMiner.summaryFormat",
            "&b⛏ &ex{count} {ore} &7| &f{drops} &7({mult}) &7| &a{xp} XP");
    }

    // Chunk Loader ActionBar
    public boolean chunkLoaderShowClaimMessage() {
        return c.getBoolean("actionbar.chunkLoader.showClaimMessage", true);
    }
    public String chunkLoaderClaimMessage() {
        return c.getString("actionbar.chunkLoader.claimMessage",
            "&a📦 Chunk claimed! &7({current}/{max})");
    }
    public String chunkLoaderUnclaimMessage() {
        return c.getString("actionbar.chunkLoader.unclaimMessage",
            "&e📦 Chunk unclaimed.");
    }

    // ==================== TAB MENU ====================

    public boolean tabMenuEnabled() {
        return c.getBoolean("tabMenu.enabled", true);
    }
    public void setTabMenuEnabled(boolean enabled) {
        c.set("tabMenu.enabled", enabled);
    }
    public int tabMenuUpdateInterval() {
        return Math.max(1, c.getInt("tabMenu.updateInterval", 4));
    }

    // Header
    public String tabMenuLogoText() {
        return c.getString("tabMenu.header.logoText", "Server Name");
    }
    public String tabMenuServerIp() {
        return c.getString("tabMenu.header.serverIp", "your.server.ip");
    }
    public String tabMenuHeaderTagline() {
        return c.getString("tabMenu.header.tagline", "");
    }
    public boolean tabMenuShowDecorations() {
        return c.getBoolean("tabMenu.header.showDecorations", true);
    }
    public String tabMenuDecorationStyle() {
        return c.getString("tabMenu.header.decorationStyle", "═");
    }
    public int tabMenuDecorationLength() {
        return Math.max(1, c.getInt("tabMenu.header.decorationLength", 10));
    }

    // Footer
    public boolean tabMenuShowPlayers() {
        return c.getBoolean("tabMenu.footer.showPlayers", true);
    }
    public boolean tabMenuShowPing() {
        return c.getBoolean("tabMenu.footer.showPing", true);
    }
    public boolean tabMenuShowTps() {
        return c.getBoolean("tabMenu.footer.showTps", true);
    }
    public boolean tabMenuShowMemory() {
        return c.getBoolean("tabMenu.footer.showMemory", false);
    }
    public boolean tabMenuShowChunkInfo() {
        return c.getBoolean("tabMenu.footer.showChunkInfo", true);
    }
    public String tabMenuFooterTagline() {
        return c.getString("tabMenu.footer.tagline", "");
    }
    public boolean tabMenuCompactMode() {
        return c.getBoolean("tabMenu.footer.compactMode", true);
    }

    // ==================== PERFORMANCE ====================

    public int blocksPerTick() {
        return Math.max(1, c.getInt("performance.blocksPerTick", 32));
    }
    public boolean requireChunkLoaded() {
        return c.getBoolean("performance.requireChunkLoaded", true);
    }

    // ==================== UPDATER ====================

    public boolean updaterEnabled() {
        return c.getBoolean("updater.enabled", true);
    }
    public boolean updaterCheckOnStartup() {
        return c.getBoolean("updater.checkOnStartup", true);
    }
    public boolean updaterNotifyAdmins() {
        return c.getBoolean("updater.notifyAdmins", true);
    }
    public boolean updaterAutoDownload() {
        return c.getBoolean("updater.autoDownload", false);
    }
    public String updaterDownloadPath() {
        return c.getString("updater.downloadPath", "update");
    }
    public String updaterGithubOwner() {
        return c.getString("updater.github.owner", "cryptofyre");
    }
    public String updaterGithubRepo() {
        return c.getString("updater.github.repo", "EssentialUtils");
    }

    /**
     * Get the underlying FileConfiguration for saving.
     */
    public FileConfiguration getConfig() {
        return c;
    }
}
