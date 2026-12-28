package org.cryptofyre.essentialUtils.util;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.inventory.ItemStack;

/**
 * Tag-backed material and tool classification helpers.
 * Using Paper/Minecraft tags ensures compatibility with newer wood and tool types (e.g. Copper tools).
 */
public final class Materials {
    private Materials() {}

    public static boolean isLog(Material m, boolean includeStripped) {
        if (!Tag.LOGS.isTagged(m)) {
            return false;
        }
        return includeStripped || !m.name().startsWith("STRIPPED_");
    }

    public static boolean isLeaf(Material m) {
        return Tag.LEAVES.isTagged(m);
    }

    public static boolean isAxe(ItemStack item) {
        return item != null && !item.getType().isAir() && Tag.ITEMS_AXES.isTagged(item.getType());
    }

    public static boolean isPickaxe(ItemStack item) {
        return item != null && !item.getType().isAir() && Tag.ITEMS_PICKAXES.isTagged(item.getType());
    }

    public static boolean isHoe(ItemStack item) {
        return item != null && !item.getType().isAir() && Tag.ITEMS_HOES.isTagged(item.getType());
    }
}
