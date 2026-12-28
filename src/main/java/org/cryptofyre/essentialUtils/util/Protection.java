package org.cryptofyre.essentialUtils.util;

import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;

/**
 * Basic block modification safety checks.
 */
public final class Protection {
    private Protection() {}

    /**
     * Verify the player is allowed to modify the block under vanilla rules
     * (not in Adventure/Spectator mode and within the world border).
     */
    public static boolean canModify(Player p, Block b) {
        if (p == null || b == null) {
            return false;
        }
        GameMode gm = p.getGameMode();
        if (gm == GameMode.ADVENTURE || gm == GameMode.SPECTATOR) {
            return false;
        }
        return b.getWorld().getWorldBorder().isInside(b.getLocation());
    }
}
