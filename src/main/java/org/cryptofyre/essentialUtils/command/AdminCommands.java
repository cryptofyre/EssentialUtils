package org.cryptofyre.essentialUtils.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.LifecycleEventManager;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.cryptofyre.essentialUtils.EssentialUtils;
import org.cryptofyre.essentialUtils.config.PluginConfig;
import org.cryptofyre.essentialUtils.features.chunkloader.ChunkLoaderFeature;
import org.cryptofyre.essentialUtils.util.TextUtil;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * Admin and player commands for EssentialUtils using Paper's Brigadier API
 * and modern Adventure Component messaging.
 */
@SuppressWarnings("UnstableApiUsage")
public class AdminCommands {
    private final EssentialUtils plugin;

    private static final List<String> MODULES = List.of(
        "treefeller", "veinminer", "autofarm", "chunkloader", "tabmenu"
    );

    public AdminCommands(EssentialUtils plugin) {
        this.plugin = plugin;
    }

    public void register() {
        LifecycleEventManager<Plugin> manager = plugin.getLifecycleManager();

        manager.registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            Commands commands = event.registrar();

            commands.register(
                buildCommand("eutils").build(),
                "EssentialUtils admin commands",
                List.of("eu", "essentialutils")
            );

            commands.register(
                buildChunkCommand("chunk").build(),
                "Manage your loaded chunks",
                List.of("chunks", "farmchunk")
            );
        });
    }

    private LiteralArgumentBuilder<CommandSourceStack> buildCommand(String name) {
        return Commands.literal(name)
            .executes(this::showHelp)

            .then(Commands.literal("status")
                .requires(source -> source.getSender().hasPermission("essentialutils.admin"))
                .executes(this::showStatus))

            .then(Commands.literal("reload")
                .requires(source -> source.getSender().hasPermission("essentialutils.admin"))
                .executes(this::reloadConfig))

            .then(Commands.literal("enable")
                .requires(source -> source.getSender().hasPermission("essentialutils.admin"))
                .then(Commands.argument("module", StringArgumentType.word())
                    .suggests(this::suggestModules)
                    .executes(this::enableModule)))

            .then(Commands.literal("disable")
                .requires(source -> source.getSender().hasPermission("essentialutils.admin"))
                .then(Commands.argument("module", StringArgumentType.word())
                    .suggests(this::suggestModules)
                    .executes(this::disableModule)))

            .then(Commands.literal("chunks")
                .requires(source -> source.getSender().hasPermission("essentialutils.admin"))
                .then(Commands.literal("list")
                    .executes(this::listAllChunks)
                    .then(Commands.argument("player", StringArgumentType.word())
                        .suggests(this::suggestOnlinePlayers)
                        .executes(this::listPlayerChunks)))
                .then(Commands.literal("unclaim")
                    .then(Commands.argument("world", StringArgumentType.word())
                        .suggests(this::suggestWorlds)
                        .then(Commands.argument("x", IntegerArgumentType.integer())
                            .then(Commands.argument("z", IntegerArgumentType.integer())
                                .executes(this::adminUnclaimChunk)))))
                .then(Commands.literal("stats")
                    .executes(this::showChunkStats)))

            .then(Commands.literal("update")
                .requires(source -> source.getSender().hasPermission("essentialutils.admin"))
                .executes(this::checkUpdate)
                .then(Commands.literal("download")
                    .executes(this::downloadUpdate)));
    }

    private LiteralArgumentBuilder<CommandSourceStack> buildChunkCommand(String name) {
        return Commands.literal(name)
            .executes(this::showChunkHelp)

            .then(Commands.literal("claim")
                .requires(source -> source.getSender() instanceof Player
                    && source.getSender().hasPermission("essentialutils.chunkloader"))
                .executes(this::claimChunk))

            .then(Commands.literal("unclaim")
                .requires(source -> source.getSender() instanceof Player
                    && source.getSender().hasPermission("essentialutils.chunkloader"))
                .executes(this::unclaimChunk))

            .then(Commands.literal("list")
                .requires(source -> source.getSender() instanceof Player)
                .executes(this::listChunks))

            .then(Commands.literal("info")
                .executes(this::chunkInfo));
    }

    private CompletableFuture<Suggestions> suggestModules(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        String input = builder.getRemaining().toLowerCase(Locale.ROOT);
        MODULES.stream()
            .filter(m -> m.startsWith(input))
            .forEach(builder::suggest);
        return builder.buildFuture();
    }

    private CompletableFuture<Suggestions> suggestOnlinePlayers(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        String input = builder.getRemaining().toLowerCase(Locale.ROOT);
        Bukkit.getOnlinePlayers().stream()
            .map(Player::getName)
            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(input))
            .forEach(builder::suggest);
        return builder.buildFuture();
    }

    private CompletableFuture<Suggestions> suggestWorlds(CommandContext<CommandSourceStack> context, SuggestionsBuilder builder) {
        String input = builder.getRemaining().toLowerCase(Locale.ROOT);
        Bukkit.getWorlds().stream()
            .map(w -> w.getName())
            .filter(name -> name.toLowerCase(Locale.ROOT).startsWith(input))
            .forEach(builder::suggest);
        return builder.buildFuture();
    }

    private int showHelp(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String version = plugin.getPluginMeta().getVersion();

        sender.sendMessage(Component.text("━━━ EssentialUtils v" + version + " ━━━", NamedTextColor.GOLD, TextDecoration.BOLD));
        sender.sendMessage(Component.text("Folia-compatible survival utilities", NamedTextColor.GRAY));
        sender.sendMessage(Component.empty());
        sender.sendMessage(cmdLine("/eutils enable <module>", "Enable a module"));
        sender.sendMessage(cmdLine("/eutils disable <module>", "Disable a module"));
        sender.sendMessage(cmdLine("/eutils status", "View module status"));
        sender.sendMessage(cmdLine("/eutils reload", "Reload configuration"));
        sender.sendMessage(Component.empty());
        sender.sendMessage(Component.text("Admin Commands:", NamedTextColor.GOLD));
        sender.sendMessage(cmdLine("/eutils chunks list [player]", "List claimed chunks"));
        sender.sendMessage(cmdLine("/eutils chunks unclaim <world> <x> <z>", "Force unclaim"));
        sender.sendMessage(cmdLine("/eutils chunks stats", "View chunk statistics"));
        sender.sendMessage(cmdLine("/eutils update", "Check for updates"));
        sender.sendMessage(Component.empty());
        sender.sendMessage(Component.text("Player Commands:", NamedTextColor.GOLD));
        sender.sendMessage(cmdLine("/chunk claim", "Claim current chunk"));
        sender.sendMessage(cmdLine("/chunk unclaim", "Unclaim current chunk"));
        sender.sendMessage(cmdLine("/chunk list", "List your claimed chunks"));
        sender.sendMessage(Component.empty());
        sender.sendMessage(Component.text("Modules: treefeller, veinminer, autofarm, chunkloader, tabmenu", NamedTextColor.GRAY));
        return Command.SINGLE_SUCCESS;
    }

    private int showChunkHelp(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        PluginConfig cfg = plugin.cfg();

        sender.sendMessage(TextUtil.chunkPrefix().append(Component.text("Commands:", NamedTextColor.WHITE)));
        sender.sendMessage(Component.empty());
        sender.sendMessage(Component.text("  ").append(cmdLine("/chunk claim", "Claim your current chunk")));
        sender.sendMessage(Component.text("  ").append(cmdLine("/chunk unclaim", "Unclaim your current chunk")));
        sender.sendMessage(Component.text("  ").append(cmdLine("/chunk list", "List your claimed chunks")));
        sender.sendMessage(Component.text("  ").append(cmdLine("/chunk info", "View chunk info")));
        sender.sendMessage(Component.empty());
        sender.sendMessage(labelValue("Max chunks per player: ", String.valueOf(cfg.chunkLoaderMaxChunksPerPlayer())));
        sender.sendMessage(Component.text("Tip: Sneak + harvest crops to auto-claim!", NamedTextColor.GRAY));
        return Command.SINGLE_SUCCESS;
    }

    private int showStatus(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        PluginConfig cfg = plugin.cfg();

        sender.sendMessage(TextUtil.prefix().append(Component.text("Module Status:", NamedTextColor.WHITE)));
        sender.sendMessage(Component.empty());

        sender.sendMessage(moduleHeader("  ⚒ Tree Feller: ", NamedTextColor.WHITE, cfg.treeFellerEnabled()));
        if (cfg.treeFellerEnabled()) {
            sender.sendMessage(treeLine("    ├ Max blocks: ", String.valueOf(cfg.treeFellerMaxBlocks())));
            sender.sendMessage(treeBool("    ├ Replant: ", cfg.treeFellerReplant()));
            sender.sendMessage(treeBool("    └ Particles: ", cfg.treeFellerParticles()));
        }

        sender.sendMessage(moduleHeader("  ⛏ Vein Miner: ", NamedTextColor.AQUA, cfg.veinMinerEnabled()));
        if (cfg.veinMinerEnabled()) {
            sender.sendMessage(treeLine("    ├ Max ores: ", String.valueOf(cfg.veinMinerMaxOres())));
            sender.sendMessage(treeBool("    ├ Fortune: ", cfg.veinMinerFortuneEnabled()));
            sender.sendMessage(Component.text("    └ Silk Touch: ", NamedTextColor.GRAY)
                .append(cfg.veinMinerSilkTouchDropsOre()
                    ? Component.text("Drops ore", NamedTextColor.GREEN)
                    : Component.text("Drops resources", NamedTextColor.RED)));
        }

        sender.sendMessage(moduleHeader("  🌾 Auto Farm: ", NamedTextColor.YELLOW, cfg.autoFarmEnabled()));
        if (cfg.autoFarmEnabled()) {
            sender.sendMessage(treeLine("    ├ Radius: ", String.valueOf(cfg.autoFarmRadius())));
            sender.sendMessage(treeBool("    └ Replant: ", cfg.autoFarmReplant()));
        }

        sender.sendMessage(moduleHeader("  📦 Chunk Loader: ", NamedTextColor.LIGHT_PURPLE, cfg.chunkLoaderEnabled()));
        if (cfg.chunkLoaderEnabled()) {
            var chunkLoader = plugin.chunkLoader();
            sender.sendMessage(treeLine("    ├ Max chunks/player: ", String.valueOf(cfg.chunkLoaderMaxChunksPerPlayer())));
            sender.sendMessage(treeBool("    ├ Auto-claim on farm: ", cfg.chunkLoaderClaimOnFarm()));
            if (chunkLoader != null) {
                sender.sendMessage(treeLine("    └ Total loaded: ", String.valueOf(chunkLoader.getTotalLoadedChunks())));
            }
        }

        sender.sendMessage(moduleHeader("  📋 Tab Menu: ", NamedTextColor.GOLD, cfg.tabMenuEnabled()));
        if (cfg.tabMenuEnabled()) {
            sender.sendMessage(treeLine("    ├ Server IP: ", cfg.tabMenuServerIp()));
            sender.sendMessage(treeLine("    └ Update interval: ", cfg.tabMenuUpdateInterval() + " ticks"));
        }

        sender.sendMessage(Component.empty());
        sender.sendMessage(labelValue("Performance: ", cfg.blocksPerTick() + " blocks/tick"));
        return Command.SINGLE_SUCCESS;
    }

    private int reloadConfig(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        plugin.reloadPlugin();

        PluginConfig cfg = plugin.cfg();
        sender.sendMessage(TextUtil.prefix().append(Component.text("Configuration reloaded!", NamedTextColor.WHITE)));
        sender.sendMessage(Component.empty());
        sender.sendMessage(Component.text("Tab Menu Config (loaded values):", NamedTextColor.GRAY));
        sender.sendMessage(labelValue("  Logo: ", cfg.tabMenuLogoText()));
        sender.sendMessage(labelValue("  Server IP: ", cfg.tabMenuServerIp()));
        sender.sendMessage(labelValue("  Decorations: ", String.valueOf(cfg.tabMenuShowDecorations())));
        sender.sendMessage(labelValue("  Decoration Length: ", String.valueOf(cfg.tabMenuDecorationLength())));
        sender.sendMessage(labelValue("  Compact Mode: ", String.valueOf(cfg.tabMenuCompactMode())));
        return Command.SINGLE_SUCCESS;
    }

    private int enableModule(CommandContext<CommandSourceStack> context) {
        return toggleModule(context, true);
    }

    private int disableModule(CommandContext<CommandSourceStack> context) {
        return toggleModule(context, false);
    }

    private int toggleModule(CommandContext<CommandSourceStack> context, boolean enable) {
        CommandSender sender = context.getSource().getSender();
        String module = StringArgumentType.getString(context, "module").toLowerCase(Locale.ROOT);
        PluginConfig cfg = plugin.cfg();

        String displayName;
        switch (module) {
            case "treefeller", "tree" -> {
                cfg.setTreeFellerEnabled(enable);
                displayName = "Tree Feller";
            }
            case "veinminer", "vein" -> {
                cfg.setVeinMinerEnabled(enable);
                displayName = "Vein Miner";
            }
            case "autofarm", "farm" -> {
                cfg.setAutoFarmEnabled(enable);
                displayName = "Auto Farm";
            }
            case "chunkloader", "chunk" -> {
                cfg.setChunkLoaderEnabled(enable);
                plugin.saveConfig();
                if (plugin.chunkLoader() != null) {
                    plugin.chunkLoader().reload();
                }
                sendToggleMessage(sender, "Chunk Loader", enable);
                return Command.SINGLE_SUCCESS;
            }
            case "tabmenu", "tab" -> {
                cfg.setTabMenuEnabled(enable);
                plugin.saveConfig();
                if (plugin.tabMenu() != null) {
                    plugin.tabMenu().reload();
                }
                sendToggleMessage(sender, "Tab Menu", enable);
                return Command.SINGLE_SUCCESS;
            }
            default -> {
                sender.sendMessage(TextUtil.error("Unknown module: ").append(Component.text(module, NamedTextColor.WHITE)));
                sender.sendMessage(Component.text("Valid modules: treefeller, veinminer, autofarm, chunkloader, tabmenu", NamedTextColor.GRAY));
                return Command.SINGLE_SUCCESS;
            }
        }

        plugin.saveConfig();
        sendToggleMessage(sender, displayName, enable);
        return Command.SINGLE_SUCCESS;
    }

    private void sendToggleMessage(CommandSender sender, String displayName, boolean enabled) {
        Component state = enabled
            ? Component.text("enabled!", NamedTextColor.GREEN)
            : Component.text("disabled!", NamedTextColor.RED);
        sender.sendMessage(
            TextUtil.prefix()
                .append(Component.text(displayName + " ", NamedTextColor.WHITE))
                .append(state)
        );
    }

    // ==================== ADMIN CHUNK COMMANDS ====================

    private int listAllChunks(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        var chunkLoader = plugin.chunkLoader();

        if (chunkLoader == null || !plugin.cfg().chunkLoaderEnabled()) {
            sender.sendMessage(TextUtil.error("Chunk Loader is disabled."));
            return Command.SINGLE_SUCCESS;
        }

        var allChunks = chunkLoader.getAllPlayerChunks();
        if (allChunks.isEmpty()) {
            sender.sendMessage(TextUtil.chunkAdminPrefix().append(Component.text("No chunks are currently claimed.", NamedTextColor.WHITE)));
            return Command.SINGLE_SUCCESS;
        }

        sender.sendMessage(Component.text("━━━ All Claimed Chunks ━━━", NamedTextColor.GOLD, TextDecoration.BOLD));
        int totalChunks = 0;

        for (Map.Entry<UUID, Set<ChunkLoaderFeature.ChunkKey>> entry : allChunks.entrySet()) {
            UUID playerId = entry.getKey();
            Set<ChunkLoaderFeature.ChunkKey> chunks = entry.getValue();

            OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(playerId);
            String playerName = offlinePlayer.getName() != null ? offlinePlayer.getName() : playerId.toString();

            sender.sendMessage(Component.empty());
            sender.sendMessage(Component.text(playerName + " ", NamedTextColor.YELLOW)
                .append(Component.text("(" + chunks.size() + " chunks):", NamedTextColor.GRAY)));
            for (var key : chunks) {
                sender.sendMessage(Component.text("  - ", NamedTextColor.GRAY)
                    .append(Component.text(key.worldName(), NamedTextColor.WHITE))
                    .append(Component.text(" @ ", NamedTextColor.GRAY))
                    .append(Component.text(key.x() + ", " + key.z(), NamedTextColor.WHITE)));
            }
            totalChunks += chunks.size();
        }

        sender.sendMessage(Component.empty());
        sender.sendMessage(Component.text("Total: ", NamedTextColor.GRAY)
            .append(Component.text(totalChunks, NamedTextColor.WHITE))
            .append(Component.text(" chunks by ", NamedTextColor.GRAY))
            .append(Component.text(allChunks.size(), NamedTextColor.WHITE))
            .append(Component.text(" players", NamedTextColor.GRAY)));
        return Command.SINGLE_SUCCESS;
    }

    private int listPlayerChunks(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String playerName = StringArgumentType.getString(context, "player");
        var chunkLoader = plugin.chunkLoader();

        if (chunkLoader == null || !plugin.cfg().chunkLoaderEnabled()) {
            sender.sendMessage(TextUtil.error("Chunk Loader is disabled."));
            return Command.SINGLE_SUCCESS;
        }

        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(playerName);
        if (target == null) {
            target = Bukkit.getPlayer(playerName);
        }
        if (target == null) {
            sender.sendMessage(TextUtil.chunkAdminPrefix()
                .append(Component.text("Player not found: ", NamedTextColor.WHITE))
                .append(Component.text(playerName, NamedTextColor.YELLOW)));
            return Command.SINGLE_SUCCESS;
        }

        var chunks = chunkLoader.getPlayerChunks(target.getUniqueId());
        String displayName = target.getName() != null ? target.getName() : target.getUniqueId().toString();

        sender.sendMessage(TextUtil.chunkAdminPrefix()
            .append(Component.text("Chunks claimed by ", NamedTextColor.WHITE))
            .append(Component.text(displayName, NamedTextColor.YELLOW))
            .append(Component.text(":", NamedTextColor.WHITE)));

        if (chunks.isEmpty()) {
            sender.sendMessage(Component.text("  No chunks claimed.", NamedTextColor.GRAY));
        } else {
            int i = 1;
            for (var key : chunks) {
                sender.sendMessage(Component.text("  " + i + ". ", NamedTextColor.GRAY)
                    .append(Component.text(key.worldName(), NamedTextColor.WHITE))
                    .append(Component.text(" @ ", NamedTextColor.GRAY))
                    .append(Component.text(key.x() + ", " + key.z(), NamedTextColor.WHITE)));
                i++;
            }
        }
        return Command.SINGLE_SUCCESS;
    }

    private int adminUnclaimChunk(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        String worldName = StringArgumentType.getString(context, "world");
        int x = IntegerArgumentType.getInteger(context, "x");
        int z = IntegerArgumentType.getInteger(context, "z");

        var chunkLoader = plugin.chunkLoader();
        if (chunkLoader == null || !plugin.cfg().chunkLoaderEnabled()) {
            sender.sendMessage(TextUtil.error("Chunk Loader is disabled."));
            return Command.SINGLE_SUCCESS;
        }

        ChunkLoaderFeature.ChunkKey key = new ChunkLoaderFeature.ChunkKey(worldName, x, z);
        UUID ownerId = chunkLoader.getChunkOwner(key);
        if (ownerId == null) {
            sender.sendMessage(TextUtil.chunkAdminPrefix().append(Component.text("This chunk is not claimed.", NamedTextColor.WHITE)));
            return Command.SINGLE_SUCCESS;
        }

        OfflinePlayer owner = Bukkit.getOfflinePlayer(ownerId);
        String ownerName = owner.getName() != null ? owner.getName() : ownerId.toString();

        if (chunkLoader.adminUnclaimChunk(key)) {
            sender.sendMessage(TextUtil.chunkAdminPrefix()
                .append(Component.text("Unclaimed chunk ", NamedTextColor.GREEN))
                .append(Component.text(worldName + " " + x + ", " + z, NamedTextColor.YELLOW)));
            sender.sendMessage(labelValue("Previous owner: ", ownerName));
        } else {
            sender.sendMessage(TextUtil.chunkAdminPrefix().append(Component.text("Failed to unclaim chunk.", NamedTextColor.RED)));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int showChunkStats(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        var chunkLoader = plugin.chunkLoader();

        if (chunkLoader == null || !plugin.cfg().chunkLoaderEnabled()) {
            sender.sendMessage(TextUtil.error("Chunk Loader is disabled."));
            return Command.SINGLE_SUCCESS;
        }

        var allChunks = chunkLoader.getAllPlayerChunks();
        int totalChunks = chunkLoader.getTotalLoadedChunks();
        int maxPerPlayer = chunkLoader.getMaxChunks();

        Map<String, Integer> worldCounts = new HashMap<>();
        Map<UUID, Integer> playerCounts = new HashMap<>();

        for (Map.Entry<UUID, Set<ChunkLoaderFeature.ChunkKey>> entry : allChunks.entrySet()) {
            playerCounts.put(entry.getKey(), entry.getValue().size());
            for (var key : entry.getValue()) {
                worldCounts.merge(key.worldName(), 1, Integer::sum);
            }
        }

        sender.sendMessage(Component.text("━━━ Chunk Loader Statistics ━━━", NamedTextColor.GOLD, TextDecoration.BOLD));
        sender.sendMessage(Component.empty());
        sender.sendMessage(labelValue("Total loaded chunks: ", String.valueOf(totalChunks)));
        sender.sendMessage(labelValue("Total players with claims: ", String.valueOf(allChunks.size())));
        sender.sendMessage(labelValue("Max chunks per player: ", String.valueOf(maxPerPlayer)));

        if (!worldCounts.isEmpty()) {
            sender.sendMessage(Component.empty());
            sender.sendMessage(Component.text("Per-World Breakdown:", NamedTextColor.GOLD));
            worldCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .forEach(e -> sender.sendMessage(labelValue("  " + e.getKey() + ": ", e.getValue() + " chunks")));
        }

        if (!playerCounts.isEmpty()) {
            sender.sendMessage(Component.empty());
            sender.sendMessage(Component.text("Top Players by Chunk Count:", NamedTextColor.GOLD));
            playerCounts.entrySet().stream()
                .sorted(Map.Entry.<UUID, Integer>comparingByValue().reversed())
                .limit(5)
                .forEach(e -> {
                    OfflinePlayer p = Bukkit.getOfflinePlayer(e.getKey());
                    String name = p.getName() != null ? p.getName() : e.getKey().toString();
                    sender.sendMessage(labelValue("  " + name + ": ", e.getValue() + " chunks"));
                });
        }
        return Command.SINGLE_SUCCESS;
    }

    // ==================== UPDATE COMMANDS ====================

    private int checkUpdate(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        var updateChecker = plugin.updateChecker();

        if (updateChecker == null) {
            sender.sendMessage(TextUtil.error("Update checker is not available."));
            return Command.SINGLE_SUCCESS;
        }

        String currentVersion = plugin.getPluginMeta().getVersion();
        sender.sendMessage(TextUtil.info("Checking for updates..."));
        sender.sendMessage(labelValue("Current version: ", currentVersion));

        updateChecker.checkForUpdates().thenAccept(hasUpdate -> runForSender(sender, () -> {
            if (hasUpdate) {
                sender.sendMessage(Component.empty());
                sender.sendMessage(TextUtil.success("Update available!"));
                sender.sendMessage(Component.text("Latest version: ", NamedTextColor.GRAY)
                    .append(Component.text(updateChecker.getLatestVersion(), NamedTextColor.GREEN)));
                sender.sendMessage(Component.empty());
                sender.sendMessage(Component.text("Use ", NamedTextColor.GRAY)
                    .append(Component.text("/eutils update download", NamedTextColor.YELLOW))
                    .append(Component.text(" to download.", NamedTextColor.GRAY)));
            } else {
                sender.sendMessage(TextUtil.success("You are running the latest version!"));
            }
        }));
        return Command.SINGLE_SUCCESS;
    }

    private int downloadUpdate(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        var updateChecker = plugin.updateChecker();

        if (updateChecker == null) {
            sender.sendMessage(TextUtil.error("Update checker is not available."));
            return Command.SINGLE_SUCCESS;
        }

        if (!updateChecker.isUpdateAvailable()) {
            sender.sendMessage(TextUtil.warn("No update available. Run ")
                .append(Component.text("/eutils update", NamedTextColor.YELLOW))
                .append(Component.text(" first.", NamedTextColor.WHITE)));
            return Command.SINGLE_SUCCESS;
        }

        sender.sendMessage(TextUtil.info("Downloading update..."));

        updateChecker.downloadUpdate().thenAccept(path -> runForSender(sender, () -> {
            if (path != null) {
                sender.sendMessage(Component.empty());
                sender.sendMessage(TextUtil.success("Download complete!"));
                sender.sendMessage(labelValue("File: ", path.toString()));
                sender.sendMessage(Component.empty());
                sender.sendMessage(Component.text("Restart the server once to apply the update.", NamedTextColor.YELLOW));
            } else {
                sender.sendMessage(TextUtil.error("Download failed. Check console for details."));
            }
        }));
        return Command.SINGLE_SUCCESS;
    }

    private void runForSender(CommandSender sender, Runnable action) {
        if (sender instanceof Player player) {
            player.getScheduler().run(plugin, task -> action.run(), null);
        } else {
            Bukkit.getGlobalRegionScheduler().execute(plugin, action);
        }
    }

    // ==================== CHUNK COMMANDS ====================

    private int claimChunk(CommandContext<CommandSourceStack> context) {
        Player player = (Player) context.getSource().getSender();
        var chunkLoader = plugin.chunkLoader();

        if (chunkLoader == null || !plugin.cfg().chunkLoaderEnabled()) {
            player.sendMessage(TextUtil.chunkPrefix().append(Component.text("This feature is disabled.", NamedTextColor.RED)));
            return Command.SINGLE_SUCCESS;
        }

        ChunkLoaderFeature.ClaimResult result = chunkLoader.claimChunk(player, player.getChunk());
        if (result.isSuccess()) {
            int current = chunkLoader.getClaimedCount(player);
            int max = chunkLoader.getMaxChunks();
            player.sendMessage(TextUtil.chunkPrefix()
                .append(Component.text("Chunk claimed! ", NamedTextColor.GREEN))
                .append(Component.text("(" + current + "/" + max + ")", NamedTextColor.GRAY)));
            player.sendMessage(Component.text("Chunk at ", NamedTextColor.GRAY)
                .append(Component.text(player.getChunk().getX() + ", " + player.getChunk().getZ(), NamedTextColor.WHITE))
                .append(Component.text(" will stay loaded.", NamedTextColor.GRAY)));
        } else {
            player.sendMessage(TextUtil.parse(result.getMessage()));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int unclaimChunk(CommandContext<CommandSourceStack> context) {
        Player player = (Player) context.getSource().getSender();
        var chunkLoader = plugin.chunkLoader();

        if (chunkLoader == null || !plugin.cfg().chunkLoaderEnabled()) {
            player.sendMessage(TextUtil.chunkPrefix().append(Component.text("This feature is disabled.", NamedTextColor.RED)));
            return Command.SINGLE_SUCCESS;
        }

        if (chunkLoader.unclaimChunk(player, player.getChunk())) {
            player.sendMessage(TextUtil.chunkPrefix().append(Component.text("Chunk unclaimed.", NamedTextColor.YELLOW)));
        } else {
            player.sendMessage(TextUtil.chunkPrefix().append(Component.text("You don't own this chunk.", NamedTextColor.RED)));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int listChunks(CommandContext<CommandSourceStack> context) {
        Player player = (Player) context.getSource().getSender();
        var chunkLoader = plugin.chunkLoader();

        if (chunkLoader == null || !plugin.cfg().chunkLoaderEnabled()) {
            player.sendMessage(TextUtil.chunkPrefix().append(Component.text("This feature is disabled.", NamedTextColor.RED)));
            return Command.SINGLE_SUCCESS;
        }

        var chunks = chunkLoader.getPlayerChunks(player.getUniqueId());
        int max = chunkLoader.getMaxChunks();

        player.sendMessage(TextUtil.chunkPrefix()
            .append(Component.text("Your Claimed Chunks ", NamedTextColor.WHITE))
            .append(Component.text("(" + chunks.size() + "/" + max + "):", NamedTextColor.GRAY)));

        if (chunks.isEmpty()) {
            player.sendMessage(Component.text("  No chunks claimed yet!", NamedTextColor.GRAY));
            player.sendMessage(Component.text("  Use ", NamedTextColor.GRAY)
                .append(Component.text("/chunk claim", NamedTextColor.YELLOW))
                .append(Component.text(" or sneak + farm to claim.", NamedTextColor.GRAY)));
        } else {
            int i = 1;
            for (var key : chunks) {
                player.sendMessage(Component.text("  " + i + ". ", NamedTextColor.GRAY)
                    .append(Component.text(key.worldName(), NamedTextColor.WHITE))
                    .append(Component.text(" @ ", NamedTextColor.GRAY))
                    .append(Component.text(key.x() + ", " + key.z(), NamedTextColor.WHITE)));
                i++;
            }
        }
        return Command.SINGLE_SUCCESS;
    }

    private int chunkInfo(CommandContext<CommandSourceStack> context) {
        CommandSender sender = context.getSource().getSender();
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextUtil.chunkPrefix().append(Component.text("You must be a player!", NamedTextColor.RED)));
            return Command.SINGLE_SUCCESS;
        }

        var chunkLoader = plugin.chunkLoader();
        var chunk = player.getChunk();

        player.sendMessage(TextUtil.chunkPrefix().append(Component.text("Chunk Info:", NamedTextColor.WHITE)));
        player.sendMessage(labelValue("  World: ", chunk.getWorld().getName()));
        player.sendMessage(labelValue("  Coordinates: ", chunk.getX() + ", " + chunk.getZ()));
        player.sendMessage(labelValue("  Block range: ",
            (chunk.getX() * 16) + " to " + (chunk.getX() * 16 + 15) + ", " +
                (chunk.getZ() * 16) + " to " + (chunk.getZ() * 16 + 15)));

        if (chunkLoader != null && plugin.cfg().chunkLoaderEnabled()) {
            Component status;
            if (chunkLoader.isClaimedBy(player, chunk)) {
                status = Component.text("Owned by you", NamedTextColor.GREEN);
            } else if (chunkLoader.isClaimed(chunk)) {
                status = Component.text("Owned by another player", NamedTextColor.YELLOW);
            } else {
                status = Component.text("Unclaimed", NamedTextColor.GRAY);
            }
            player.sendMessage(Component.text("  Status: ", NamedTextColor.GRAY).append(status));
        }
        return Command.SINGLE_SUCCESS;
    }

    // ==================== COMPONENT HELPERS ====================

    private static Component cmdLine(String command, String description) {
        return Component.text(command, NamedTextColor.YELLOW)
            .append(Component.text(" - " + description, NamedTextColor.GRAY));
    }

    private static Component labelValue(String label, String value) {
        return Component.text(label, NamedTextColor.GRAY)
            .append(Component.text(value, NamedTextColor.WHITE));
    }

    private static Component treeLine(String label, String value) {
        return Component.text(label, NamedTextColor.GRAY)
            .append(Component.text(value, NamedTextColor.WHITE));
    }

    private static Component treeBool(String label, boolean enabled) {
        return Component.text(label, NamedTextColor.GRAY)
            .append(enabled
                ? Component.text("Yes", NamedTextColor.GREEN)
                : Component.text("No", NamedTextColor.RED));
    }

    private static Component moduleHeader(String label, NamedTextColor color, boolean enabled) {
        return Component.text(label, color)
            .append(enabled
                ? Component.text("✓ Enabled", NamedTextColor.GREEN)
                : Component.text("✗ Disabled", NamedTextColor.RED));
    }
}
