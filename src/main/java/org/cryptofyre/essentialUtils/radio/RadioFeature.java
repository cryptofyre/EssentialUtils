package org.cryptofyre.essentialUtils.radio;

import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.cryptofyre.essentialUtils.EssentialUtils;
import org.cryptofyre.essentialUtils.config.PluginConfig;
import su.plo.voice.api.server.PlasmoVoiceServer;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Coordinates the optional PlasmoVoice radio addon and SakiNET TCP bridge.
 * Fully Folia-compatible: player notifications run through each player's scheduler.
 */
@SuppressWarnings("UnstableApiUsage")
public final class RadioFeature {
    private final EssentialUtils plugin;
    private final AtomicReference<RadioTrackInfo> currentTrack = new AtomicReference<>(RadioTrackInfo.IDLE);

    private volatile RadioPlasmoAddon addon;
    private volatile RadioBridgeServer bridge;

    public RadioFeature(EssentialUtils plugin) {
        this.plugin = plugin;
    }

    public void start() {
        PluginConfig cfg = plugin.cfg();
        if (!cfg.radioEnabled()) {
            return;
        }
        if (cfg.radioAuthToken() == null || cfg.radioAuthToken().isBlank()) {
            plugin.getLogger().warning("[Radio] Enabled in config.yml but modules.radio.authToken is empty; bridge will stay off.");
            return;
        }
        if (!Bukkit.getPluginManager().isPluginEnabled("PlasmoVoice")) {
            plugin.getLogger().warning("[Radio] PlasmoVoice is not installed/enabled; radio broadcast is disabled.");
            return;
        }

        try {
            RadioPlasmoAddon radioAddon = new RadioPlasmoAddon(cfg, plugin.getLogger());
            PlasmoVoiceServer.getAddonsLoader().load(radioAddon);
            this.addon = radioAddon;

            RadioBridgeServer server = new RadioBridgeServer(
                cfg.radioBindHost(),
                cfg.radioPort(),
                cfg.radioAuthToken(),
                radioAddon::pushOpusFrame,
                this::handleTrackUpdate,
                this::handleEndOfStream,
                plugin.getLogger()
            );
            server.start();
            this.bridge = server;
        } catch (IOException | RuntimeException ex) {
            plugin.getLogger().warning("[Radio] Failed to start PlasmoVoice bridge: " + ex.getMessage());
            shutdown();
        }
    }

    public void registerCommands() {
        plugin.getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            Commands commands = event.registrar();
            commands.register(
                Commands.literal("radio")
                    .requires(src -> src.getSender().hasPermission("essentialutils.radio"))
                    .executes(ctx -> {
                        RadioTrackInfo info = currentTrack.get();
                        boolean live = bridge != null && bridge.isConnected() && info.playing();
                        if (!live) {
                            ctx.getSource().getSender().sendMessage(
                                Component.text("[Radio] ", NamedTextColor.LIGHT_PURPLE)
                                    .append(Component.text("Nothing is broadcasting right now.", NamedTextColor.GRAY))
                            );
                        } else {
                            ctx.getSource().getSender().sendMessage(
                                Component.text("[Radio] ", NamedTextColor.LIGHT_PURPLE)
                                    .append(Component.text("Now playing: ", NamedTextColor.GRAY))
                                    .append(Component.text(info.formatDisplayLine(), NamedTextColor.WHITE))
                            );
                        }
                        return com.mojang.brigadier.Command.SINGLE_SUCCESS;
                    })
                    .then(Commands.literal("mute")
                        .executes(ctx -> {
                            if (ctx.getSource().getSender() instanceof Player player && addon != null) {
                                addon.setMuted(player.getUniqueId(), true);
                                player.sendMessage(Component.text("[Radio] Muted.", NamedTextColor.GRAY));
                            }
                            return com.mojang.brigadier.Command.SINGLE_SUCCESS;
                        }))
                    .then(Commands.literal("unmute")
                        .executes(ctx -> {
                            if (ctx.getSource().getSender() instanceof Player player && addon != null) {
                                addon.setMuted(player.getUniqueId(), false);
                                player.sendMessage(Component.text("[Radio] Unmuted.", NamedTextColor.GREEN));
                            }
                            return com.mojang.brigadier.Command.SINGLE_SUCCESS;
                        }))
                    .build(),
                "Listen to or mute Cider Radio",
                List.of("cradio")
            );
        });
    }

    public void reload() {
        shutdown();
        start();
    }

    public void shutdown() {
        RadioBridgeServer server = this.bridge;
        this.bridge = null;
        if (server != null) {
            server.stop();
        }
        RadioPlasmoAddon radioAddon = this.addon;
        this.addon = null;
        if (radioAddon != null) {
            radioAddon.shutdown();
        }
        currentTrack.set(RadioTrackInfo.IDLE);
    }

    public RadioTrackInfo getCurrentTrack() {
        return currentTrack.get();
    }

    private void handleTrackUpdate(RadioTrackInfo info) {
        currentTrack.set(info);
        if (!info.playing() || !plugin.cfg().radioAnnounceInActionBar()) {
            return;
        }
        String label = info.formatDisplayLine();
        RadioPlasmoAddon radioAddon = this.addon;
        Component message = Component.text("♪ ", NamedTextColor.LIGHT_PURPLE)
            .append(Component.text(label, NamedTextColor.WHITE));
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (radioAddon != null && radioAddon.isMuted(player.getUniqueId())) {
                continue;
            }
            player.getScheduler().run(plugin, task -> plugin.actionBar().showTimed(player, message, 80), null);
        }
    }

    private void handleEndOfStream() {
        currentTrack.set(RadioTrackInfo.IDLE);
        RadioPlasmoAddon radioAddon = this.addon;
        if (radioAddon != null) {
            radioAddon.endStream();
        }
    }
}
