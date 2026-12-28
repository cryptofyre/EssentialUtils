package org.cryptofyre.essentialUtils;

import org.bukkit.plugin.java.JavaPlugin;
import org.cryptofyre.essentialUtils.command.AdminCommands;
import org.cryptofyre.essentialUtils.config.ConfigMigrator;
import org.cryptofyre.essentialUtils.config.PluginConfig;
import org.cryptofyre.essentialUtils.features.chunkloader.ChunkLoaderFeature;
import org.cryptofyre.essentialUtils.indicator.ActionBarService;
import org.cryptofyre.essentialUtils.indicator.TabMenuService;
import org.cryptofyre.essentialUtils.listener.ActivationListener;
import org.cryptofyre.essentialUtils.radio.RadioFeature;
import org.cryptofyre.essentialUtils.state.StateManager;
import org.cryptofyre.essentialUtils.updater.UpdateChecker;
import org.cryptofyre.essentialUtils.work.WorkService;

/**
 * EssentialUtils - Folia-compatible survival utilities plugin.
 *
 * Features:
 * - Tree Feller: Crouch + axe to fell entire trees
 * - Vein Miner: Always active with pickaxe on ores
 * - Auto Farm: Always active with hoe on mature crops
 * - Chunk Loader: Keep player-claimed farm chunks loaded
 * - Tab Menu: Animated logo and server info
 */
public final class EssentialUtils extends JavaPlugin {
    private static volatile EssentialUtils instance;
    private volatile PluginConfig cfg;
    private StateManager states;
    private WorkService work;
    private ActionBarService actionBar;
    private ChunkLoaderFeature chunkLoader;
    private TabMenuService tabMenu;
    private RadioFeature radio;
    private volatile UpdateChecker updateChecker;

    @Override
    public void onEnable() {
        instance = this;

        saveDefaultConfig();
        new ConfigMigrator(this).migrate();

        reloadConfig();
        loadPluginConfig();

        states = new StateManager();
        actionBar = new ActionBarService(this);
        work = new WorkService(this, states, actionBar);

        chunkLoader = new ChunkLoaderFeature(this);
        tabMenu = new TabMenuService(this);

        getServer().getPluginManager().registerEvents(
            new ActivationListener(this, states, work, actionBar, chunkLoader, tabMenu),
            this
        );

        new AdminCommands(this).register();

        radio = new RadioFeature(this);
        radio.registerCommands();
        radio.start();

        initUpdateChecker();
        updateChecker.runStartupCheck();

        getLogger().info("EssentialUtils enabled (Folia-compatible)");
        getLogger().info("  Tree Feller: " + (cfg.treeFellerEnabled() ? "Enabled" : "Disabled"));
        getLogger().info("  Vein Miner: " + (cfg.veinMinerEnabled() ? "Enabled" : "Disabled"));
        getLogger().info("  Auto Farm: " + (cfg.autoFarmEnabled() ? "Enabled" : "Disabled"));
        getLogger().info("  Chunk Loader: " + (cfg.chunkLoaderEnabled() ? "Enabled" : "Disabled"));
        getLogger().info("  Tab Menu: " + (cfg.tabMenuEnabled() ? "Enabled" : "Disabled"));
        getLogger().info("  Radio: " + (cfg.radioEnabled() ? "Enabled" : "Disabled"));
    }

    @Override
    public void onDisable() {
        if (radio != null) radio.shutdown();
        if (work != null) work.shutdown();
        if (actionBar != null) actionBar.shutdown();
        if (chunkLoader != null) chunkLoader.shutdown();
        if (tabMenu != null) tabMenu.shutdown();
        if (states != null) states.clear();
        getLogger().info("EssentialUtils disabled.");
    }

    /**
     * Load or reload the plugin configuration snapshot.
     */
    public void loadPluginConfig() {
        this.cfg = new PluginConfig(getConfig());
    }

    /**
     * Full live reload of config and all configurable services.
     */
    public void reloadPlugin() {
        reloadConfig();
        loadPluginConfig();
        if (chunkLoader != null) chunkLoader.reload();
        if (tabMenu != null) tabMenu.reload();
        if (radio != null) radio.reload();
        initUpdateChecker();
    }

    private void initUpdateChecker() {
        PluginConfig c = this.cfg;
        this.updateChecker = new UpdateChecker(
            this,
            c.updaterGithubOwner(),
            c.updaterGithubRepo(),
            c.updaterEnabled(),
            c.updaterCheckOnStartup(),
            c.updaterNotifyAdmins(),
            c.updaterAutoDownload(),
            c.updaterDownloadPath()
        );
    }

    // ==================== ACCESSORS ====================

    public static EssentialUtils get() {
        return instance;
    }

    public PluginConfig cfg() {
        return cfg;
    }

    public StateManager states() {
        return states;
    }

    public WorkService work() {
        return work;
    }

    public ActionBarService actionBar() {
        return actionBar;
    }

    public ChunkLoaderFeature chunkLoader() {
        return chunkLoader;
    }

    public TabMenuService tabMenu() {
        return tabMenu;
    }

    public RadioFeature radio() {
        return radio;
    }

    public UpdateChecker updateChecker() {
        return updateChecker;
    }
}
