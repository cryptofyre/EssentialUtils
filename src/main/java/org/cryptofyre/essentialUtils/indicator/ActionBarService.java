package org.cryptofyre.essentialUtils.indicator;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.cryptofyre.essentialUtils.EssentialUtils;
import org.cryptofyre.essentialUtils.util.TextUtil;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Service for displaying actionbar messages with automatic clearing.
 * Folia-compatible using per-player scheduling.
 * Uses Adventure API (MiniMessage + legacy codes) via {@link TextUtil}.
 */
public class ActionBarService {
    private final EssentialUtils plugin;
    private final Map<UUID, ScheduledTask> clearTasks = new ConcurrentHashMap<>();
    private final Map<UUID, Component> persistentMessages = new ConcurrentHashMap<>();
    private final Map<UUID, ScheduledTask> persistentTasks = new ConcurrentHashMap<>();

    public ActionBarService(EssentialUtils plugin) {
        this.plugin = plugin;
    }

    public void showTimed(Player player, String message, int durationTicks) {
        showTimed(player, TextUtil.parse(message), durationTicks);
    }

    public void showTimed(Player player, Component message, int durationTicks) {
        if (player == null || !player.isOnline()) return;

        int safeTicks = Math.max(1, durationTicks);
        cancelClearTask(player);
        player.sendActionBar(message);

        UUID id = player.getUniqueId();
        ScheduledTask task = player.getScheduler().runDelayed(plugin, t -> {
            Component persistent = persistentMessages.get(id);
            if (persistent == null) {
                player.sendActionBar(Component.empty());
            } else {
                player.sendActionBar(persistent);
            }
            clearTasks.remove(id);
        }, null, safeTicks);

        if (task != null) {
            clearTasks.put(id, task);
        }
    }

    public void showPersistent(Player player, String message) {
        showPersistent(player, TextUtil.parse(message));
    }

    public void showPersistent(Player player, Component message) {
        if (player == null || !player.isOnline()) return;

        cancelPersistentTask(player);

        UUID id = player.getUniqueId();
        persistentMessages.put(id, message);
        player.sendActionBar(message);

        ScheduledTask task = player.getScheduler().runAtFixedRate(plugin, t -> {
            Component msg = persistentMessages.get(id);
            if (msg != null && player.isOnline()) {
                player.sendActionBar(msg);
            } else {
                t.cancel();
                persistentTasks.remove(id);
            }
        }, null, 20L, 20L);

        if (task != null) {
            persistentTasks.put(id, task);
        }
    }

    public void updatePersistent(Player player, String message) {
        updatePersistent(player, TextUtil.parse(message));
    }

    public void updatePersistent(Player player, Component message) {
        if (player == null || !player.isOnline()) return;

        if (persistentMessages.containsKey(player.getUniqueId())) {
            persistentMessages.put(player.getUniqueId(), message);
            player.sendActionBar(message);
        } else {
            showPersistent(player, message);
        }
    }

    public void clearPersistent(Player player) {
        if (player == null) return;

        persistentMessages.remove(player.getUniqueId());
        cancelPersistentTask(player);

        if (player.isOnline()) {
            player.sendActionBar(Component.empty());
        }
    }

    public boolean hasPersistent(Player player) {
        return player != null && persistentMessages.containsKey(player.getUniqueId());
    }

    public void showOnce(Player player, String message) {
        showOnce(player, TextUtil.parse(message));
    }

    public void showOnce(Player player, Component message) {
        if (player != null && player.isOnline()) {
            player.sendActionBar(message);
        }
    }

    public void cleanup(Player player) {
        if (player == null) return;

        UUID id = player.getUniqueId();
        persistentMessages.remove(id);
        cancelClearTask(player);
        cancelPersistentTask(player);
    }

    public void shutdown() {
        clearTasks.values().forEach(ScheduledTask::cancel);
        clearTasks.clear();
        persistentTasks.values().forEach(ScheduledTask::cancel);
        persistentTasks.clear();
        persistentMessages.clear();
    }

    private void cancelClearTask(Player player) {
        ScheduledTask existing = clearTasks.remove(player.getUniqueId());
        if (existing != null) {
            existing.cancel();
        }
    }

    private void cancelPersistentTask(Player player) {
        ScheduledTask existing = persistentTasks.remove(player.getUniqueId());
        if (existing != null) {
            existing.cancel();
        }
    }
}
