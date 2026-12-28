package org.cryptofyre.essentialUtils.indicator;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.cryptofyre.essentialUtils.EssentialUtils;
import org.cryptofyre.essentialUtils.config.PluginConfig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Tab Menu Service - Displays a stylized player list header and footer.
 * Precomputes shared header, decoration line, and global server metrics once per
 * animation frame to minimize per-player allocations.
 * Folia-compatible: detects unsupported global TPS once without throwing per-tick exceptions.
 */
public class TabMenuService {
    private final EssentialUtils plugin;

    private volatile ScheduledTask updateTask;
    private volatile boolean tpsSupported;
    private int animationFrame = 0;

    private static final TextColor[] GRADIENT_COLORS = {
        TextColor.color(0xFF6B6B),
        TextColor.color(0xFFA07A),
        TextColor.color(0xFFD93D),
        TextColor.color(0x6BCB77),
        TextColor.color(0x4D96FF),
        TextColor.color(0x9B59B6),
        TextColor.color(0xE056FD),
        TextColor.color(0xFF6B6B),
    };

    private static final TextColor ACCENT_GOLD = TextColor.color(0xF4A460);
    private static final TextColor ACCENT_GREEN = TextColor.color(0x28A745);
    private static final TextColor ACCENT_LIGHT = TextColor.color(0xDFE6E9);
    private static final TextColor ACCENT_DARK = TextColor.color(0x636E72);

    private static final TextColor STATUS_GOOD = TextColor.color(0x00FF7F);
    private static final TextColor STATUS_MED = TextColor.color(0xFFD700);
    private static final TextColor STATUS_BAD = TextColor.color(0xFF4500);

    public TabMenuService(EssentialUtils plugin) {
        this.plugin = plugin;
        this.tpsSupported = detectTpsSupport();

        if (cfg().tabMenuEnabled()) {
            startUpdateLoop();
        }
    }

    private PluginConfig cfg() {
        return plugin.cfg();
    }

    private boolean detectTpsSupport() {
        try {
            double[] tps = Bukkit.getTPS();
            return tps != null && tps.length > 0;
        } catch (UnsupportedOperationException e) {
            return false;
        }
    }

    private void startUpdateLoop() {
        int updateInterval = cfg().tabMenuUpdateInterval();

        updateTask = plugin.getServer().getGlobalRegionScheduler().runAtFixedRate(
            plugin,
            task -> updateAllPlayers(),
            20L,
            updateInterval
        );
    }

    /**
     * Reload the tab menu task and apply/clear header and footer immediately.
     */
    public void reload() {
        ScheduledTask existing = updateTask;
        if (existing != null) {
            existing.cancel();
            updateTask = null;
        }

        if (cfg().tabMenuEnabled()) {
            startUpdateLoop();
            updateAllPlayers();
        } else {
            clearAllPlayers();
        }
    }

    private void clearAllPlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
        }
    }

    private void updateAllPlayers() {
        PluginConfig c = cfg();
        if (!c.tabMenuEnabled()) return;

        Collection<? extends Player> players = Bukkit.getOnlinePlayers();
        if (players.isEmpty()) return;

        animationFrame = (animationFrame + 1) % (GRADIENT_COLORS.length * 8);

        // Precompute shared frame data ONCE per tick
        Component decorativeLine = c.tabMenuShowDecorations() ? buildDecorativeLine(c) : Component.empty();
        Component header = buildHeader(c, decorativeLine);
        int onlineCount = players.size();
        int maxPlayers = Bukkit.getMaxPlayers();
        double tps = (c.tabMenuShowTps() && tpsSupported) ? readTps() : -1.0;

        long usedMB = 0;
        long maxMB = 1;
        if (c.tabMenuShowMemory()) {
            Runtime runtime = Runtime.getRuntime();
            usedMB = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);
            maxMB = Math.max(1, runtime.maxMemory() / (1024 * 1024));
        }

        for (Player player : players) {
            Component footer = buildFooter(c, decorativeLine, player, onlineCount, maxPlayers, tps, usedMB, maxMB);
            player.sendPlayerListHeaderAndFooter(header, footer);
        }
    }

    public void updatePlayer(Player player) {
        PluginConfig c = cfg();
        if (!c.tabMenuEnabled()) return;

        Component decorativeLine = c.tabMenuShowDecorations() ? buildDecorativeLine(c) : Component.empty();
        Component header = buildHeader(c, decorativeLine);
        int onlineCount = Bukkit.getOnlinePlayers().size();
        int maxPlayers = Bukkit.getMaxPlayers();
        double tps = (c.tabMenuShowTps() && tpsSupported) ? readTps() : -1.0;

        long usedMB = 0;
        long maxMB = 1;
        if (c.tabMenuShowMemory()) {
            Runtime runtime = Runtime.getRuntime();
            usedMB = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);
            maxMB = Math.max(1, runtime.maxMemory() / (1024 * 1024));
        }

        Component footer = buildFooter(c, decorativeLine, player, onlineCount, maxPlayers, tps, usedMB, maxMB);
        player.sendPlayerListHeaderAndFooter(header, footer);
    }

    private Component buildHeader(PluginConfig c, Component decorativeLine) {
        TextComponent.Builder builder = Component.text();

        if (c.tabMenuShowDecorations()) {
            builder.append(Component.newline());
            builder.append(decorativeLine);
        }
        builder.append(Component.newline());

        builder.append(buildAnimatedLogo(c.tabMenuLogoText()));
        builder.append(Component.newline());

        String tagline = c.tabMenuHeaderTagline();
        if (!tagline.isEmpty()) {
            builder.append(Component.text(tagline, ACCENT_DARK).decorate(TextDecoration.ITALIC));
            builder.append(Component.newline());
        }

        String serverIp = c.tabMenuServerIp();
        if (!serverIp.isEmpty()) {
            if (c.tabMenuShowDecorations()) {
                builder.append(Component.text("✦ ", ACCENT_GOLD))
                    .append(Component.text(serverIp, ACCENT_LIGHT).decorate(TextDecoration.BOLD))
                    .append(Component.text(" ✦", ACCENT_GOLD));
            } else {
                builder.append(Component.text(serverIp, ACCENT_LIGHT).decorate(TextDecoration.BOLD));
            }
            builder.append(Component.newline());
        }

        if (c.tabMenuShowDecorations()) {
            builder.append(decorativeLine);
            builder.append(Component.newline());
        }

        return builder.build();
    }

    private Component buildAnimatedLogo(String logoText) {
        if (logoText.isEmpty()) return Component.empty();

        TextComponent.Builder builder = Component.text();
        int len = logoText.length();
        for (int i = 0; i < len; i++) {
            float phase = (animationFrame / 8.0f + i / (float) len) % 1.0f;
            TextColor color = interpolateGradient(phase);
            builder.append(Component.text(String.valueOf(logoText.charAt(i)), color).decorate(TextDecoration.BOLD));
        }
        return builder.build();
    }

    private TextColor interpolateGradient(float phase) {
        float scaledPhase = phase * (GRADIENT_COLORS.length - 1);
        int index1 = (int) scaledPhase;
        int index2 = (index1 + 1) % GRADIENT_COLORS.length;
        float t = scaledPhase - index1;

        TextColor c1 = GRADIENT_COLORS[index1];
        TextColor c2 = GRADIENT_COLORS[index2];

        int r = (int) (c1.red() + (c2.red() - c1.red()) * t);
        int g = (int) (c1.green() + (c2.green() - c1.green()) * t);
        int b = (int) (c1.blue() + (c2.blue() - c1.blue()) * t);

        return TextColor.color(r, g, b);
    }

    private Component buildDecorativeLine(PluginConfig c) {
        String style = c.tabMenuDecorationStyle();
        int length = c.tabMenuDecorationLength();

        TextComponent.Builder builder = Component.text();
        for (int i = 0; i < length; i++) {
            float phase = (animationFrame / 16.0f + i / (float) length) % 1.0f;
            int brightness = (int) (60 + Math.sin(phase * Math.PI * 2) * 20);
            TextColor color = TextColor.color(brightness + 40, brightness + 50, brightness + 60);
            builder.append(Component.text(style, color));
        }
        return builder.build();
    }

    private Component buildFooter(
        PluginConfig c,
        Component decorativeLine,
        Player player,
        int onlineCount,
        int maxPlayers,
        double tps,
        long usedMB,
        long maxMB
    ) {
        TextComponent.Builder builder = Component.text();

        if (c.tabMenuShowDecorations()) {
            builder.append(Component.newline());
            builder.append(decorativeLine);
        }
        builder.append(Component.newline());

        if (c.tabMenuCompactMode()) {
            builder.append(buildCompactStats(c, player, onlineCount, maxPlayers, tps, usedMB, maxMB));
        } else {
            builder.append(buildExpandedStats(c, player, onlineCount, maxPlayers, tps, usedMB, maxMB));
        }

        if (c.chunkLoaderEnabled() && c.tabMenuShowChunkInfo()) {
            var chunkLoader = plugin.chunkLoader();
            if (chunkLoader != null) {
                int claimed = chunkLoader.getClaimedCount(player);
                int maxChunks = chunkLoader.getMaxChunks();
                builder.append(Component.text("📦 ", ACCENT_GOLD))
                    .append(Component.text(claimed, ACCENT_GREEN).decorate(TextDecoration.BOLD))
                    .append(Component.text("/" + maxChunks, ACCENT_DARK))
                    .append(Component.newline());
            }
        }

        String tagline = c.tabMenuFooterTagline();
        if (!tagline.isEmpty()) {
            builder.append(Component.text(tagline, ACCENT_DARK).decorate(TextDecoration.ITALIC));
            builder.append(Component.newline());
        }

        if (c.tabMenuShowDecorations()) {
            builder.append(decorativeLine);
            builder.append(Component.newline());
        }

        return builder.build();
    }

    private Component buildCompactStats(
        PluginConfig c,
        Player player,
        int onlineCount,
        int maxPlayers,
        double tps,
        long usedMB,
        long maxMB
    ) {
        List<Component> parts = new ArrayList<>(4);

        if (c.tabMenuShowPlayers()) {
            parts.add(
                Component.text("👥 ", ACCENT_GREEN)
                    .append(Component.text(onlineCount, ACCENT_GOLD).decorate(TextDecoration.BOLD))
                    .append(Component.text("/" + maxPlayers, ACCENT_DARK))
            );
        }

        if (c.tabMenuShowPing()) {
            int ping = player.getPing();
            TextColor pingColor = ping < 50 ? STATUS_GOOD : (ping < 150 ? STATUS_MED : STATUS_BAD);
            parts.add(
                Component.text("📶 ", pingColor)
                    .append(Component.text(ping + "ms", pingColor).decorate(TextDecoration.BOLD))
            );
        }

        if (tps >= 0.0) {
            TextColor tpsColor = tps >= 19.0 ? STATUS_GOOD : (tps >= 15.0 ? STATUS_MED : STATUS_BAD);
            parts.add(
                Component.text("⚡ ", tpsColor)
                    .append(Component.text(String.format("%.0f", tps), tpsColor).decorate(TextDecoration.BOLD))
            );
        }

        if (c.tabMenuShowMemory()) {
            double memPercent = (double) usedMB / maxMB;
            TextColor memColor = memPercent < 0.7 ? STATUS_GOOD : (memPercent < 0.9 ? STATUS_MED : STATUS_BAD);
            parts.add(
                Component.text("💾 ", memColor)
                    .append(Component.text(usedMB + "MB", memColor).decorate(TextDecoration.BOLD))
            );
        }

        TextComponent.Builder builder = Component.text();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                builder.append(Component.text("  ", ACCENT_DARK));
            }
            builder.append(parts.get(i));
        }
        builder.append(Component.newline());
        return builder.build();
    }

    private Component buildExpandedStats(
        PluginConfig c,
        Player player,
        int onlineCount,
        int maxPlayers,
        double tps,
        long usedMB,
        long maxMB
    ) {
        TextComponent.Builder builder = Component.text();

        if (c.tabMenuShowPlayers()) {
            builder.append(Component.text("👥 ", ACCENT_GREEN))
                .append(Component.text("Players: ", ACCENT_LIGHT))
                .append(Component.text(onlineCount, ACCENT_GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("/" + maxPlayers, ACCENT_DARK))
                .append(Component.newline());
        }

        if (c.tabMenuShowPing()) {
            int ping = player.getPing();
            TextColor pingColor = ping < 50 ? STATUS_GOOD : (ping < 150 ? STATUS_MED : STATUS_BAD);
            builder.append(Component.text("📶 ", pingColor))
                .append(Component.text("Ping: ", ACCENT_LIGHT))
                .append(Component.text(ping + "ms", pingColor).decorate(TextDecoration.BOLD))
                .append(Component.newline());
        }

        if (tps >= 0.0) {
            TextColor tpsColor = tps >= 19.0 ? STATUS_GOOD : (tps >= 15.0 ? STATUS_MED : STATUS_BAD);
            builder.append(Component.text("⚡ ", tpsColor))
                .append(Component.text("TPS: ", ACCENT_LIGHT))
                .append(Component.text(String.format("%.1f", tps), tpsColor).decorate(TextDecoration.BOLD))
                .append(Component.newline());
        }

        if (c.tabMenuShowMemory()) {
            double memPercent = (double) usedMB / maxMB;
            TextColor memColor = memPercent < 0.7 ? STATUS_GOOD : (memPercent < 0.9 ? STATUS_MED : STATUS_BAD);
            builder.append(Component.text("💾 ", memColor))
                .append(Component.text("Memory: ", ACCENT_LIGHT))
                .append(Component.text(usedMB + "MB", memColor).decorate(TextDecoration.BOLD))
                .append(Component.text("/" + maxMB + "MB", ACCENT_DARK))
                .append(Component.newline());
        }

        return builder.build();
    }

    private double readTps() {
        try {
            double[] tps = Bukkit.getTPS();
            return Math.min(20.0, tps[0]);
        } catch (UnsupportedOperationException e) {
            tpsSupported = false;
            return -1.0;
        }
    }

    public void onPlayerJoin(Player player) {
        if (cfg().tabMenuEnabled()) {
            player.getScheduler().runDelayed(plugin, task -> updatePlayer(player), null, 5L);
        }
    }

    public void shutdown() {
        ScheduledTask existing = updateTask;
        if (existing != null) {
            existing.cancel();
            updateTask = null;
        }
        clearAllPlayers();
    }
}
