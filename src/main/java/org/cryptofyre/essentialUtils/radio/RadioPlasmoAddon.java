package org.cryptofyre.essentialUtils.radio;

import org.cryptofyre.essentialUtils.config.PluginConfig;
import su.plo.voice.api.addon.AddonInitializer;
import su.plo.voice.api.addon.AddonLoaderScope;
import su.plo.voice.api.addon.InjectPlasmoVoice;
import su.plo.voice.api.addon.annotation.Addon;
import su.plo.voice.api.server.PlasmoVoiceServer;
import su.plo.voice.api.server.audio.line.ServerSourceLine;
import su.plo.voice.api.server.audio.source.AudioSender;
import su.plo.voice.api.server.audio.source.ServerBroadcastSource;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * PlasmoVoice server addon that publishes the dedicated Cider Radio source line
 * and broadcasts pre-encoded Opus frames from SakiNET.
 */
@Addon(
    id = "essentialutils-radio",
    name = "EssentialUtils Radio",
    version = "1.0.0",
    authors = {"cryptofyre"},
    scope = AddonLoaderScope.SERVER
)
public final class RadioPlasmoAddon implements AddonInitializer {
    private final PluginConfig cfg;
    private final Logger logger;
    private final Set<UUID> mutedPlayers = ConcurrentHashMap.newKeySet();

    @InjectPlasmoVoice
    private PlasmoVoiceServer voiceServer;

    private volatile ServerSourceLine sourceLine;
    private volatile ServerBroadcastSource broadcastSource;
    private volatile LiveOpusFrameProvider frameProvider;
    private volatile AudioSender audioSender;

    public RadioPlasmoAddon(PluginConfig cfg, Logger logger) {
        this.cfg = cfg;
        this.logger = logger;
    }

    @Override
    public void onAddonInitialize() {
        String lineName = cfg.radioSourceLineName();
        double defaultVolume = cfg.radioDefaultVolume();
        boolean stereo = cfg.radioStereo();

        this.sourceLine = voiceServer.getSourceLineManager()
            .createBuilder(
                this,
                lineName,
                cfg.radioDisplayName(),
                "plasmovoice:textures/icons/speaker_group.png",
                10
            )
            .setDefaultVolume(defaultVolume)
            .build();

        this.broadcastSource = sourceLine.createBroadcastSource(stereo);
        this.broadcastSource.addFilter(player -> !mutedPlayers.contains(player.getInstance().getUuid()));

        this.frameProvider = new LiveOpusFrameProvider(
            LiveOpusFrameProvider.DEFAULT_CAPACITY,
            frame -> {
                try {
                    return voiceServer.getDefaultEncryption().encrypt(frame);
                } catch (su.plo.voice.api.encryption.EncryptionException ex) {
                    logger.fine("[Radio] Failed to encrypt Opus frame: " + ex.getMessage());
                    return null;
                }
            }
        );
        this.audioSender = broadcastSource.createAudioSender(frameProvider);
        this.audioSender.start();
        logger.info("[Radio] PlasmoVoice source line '" + lineName + "' initialized (stereo=" + stereo + ").");
    }

    @Override
    public void onAddonShutdown() {
        shutdown();
    }

    public void pushOpusFrame(byte[] opusFrame) {
        LiveOpusFrameProvider provider = this.frameProvider;
        if (provider != null) {
            provider.pushRawOpus(opusFrame);
        }
    }

    public void endStream() {
        LiveOpusFrameProvider provider = this.frameProvider;
        if (provider != null) {
            provider.markEndOfStream();
        }
    }

    public boolean toggleMute(UUID playerId) {
        if (!mutedPlayers.add(playerId)) {
            mutedPlayers.remove(playerId);
            return false;
        }
        return true;
    }

    public void setMuted(UUID playerId, boolean muted) {
        if (muted) {
            mutedPlayers.add(playerId);
        } else {
            mutedPlayers.remove(playerId);
        }
    }

    public boolean isMuted(UUID playerId) {
        return mutedPlayers.contains(playerId);
    }

    public int bufferedFrames() {
        LiveOpusFrameProvider provider = this.frameProvider;
        return provider != null ? provider.bufferedFrames() : 0;
    }

    public void shutdown() {
        LiveOpusFrameProvider provider = this.frameProvider;
        if (provider != null) {
            provider.close();
        }
        AudioSender sender = this.audioSender;
        if (sender != null) {
            sender.stop();
        }
        ServerBroadcastSource source = this.broadcastSource;
        ServerSourceLine line = this.sourceLine;
        if (source != null && line != null) {
            line.removeSource(source);
        }
        this.audioSender = null;
        this.broadcastSource = null;
        this.frameProvider = null;
    }
}
