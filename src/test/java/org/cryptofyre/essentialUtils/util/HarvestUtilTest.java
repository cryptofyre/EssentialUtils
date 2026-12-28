package org.cryptofyre.essentialUtils.util;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HarvestUtilTest {

    @Test
    void pickaxeTiersIncludeCopper() {
        assertEquals(0, HarvestUtil.pickaxeTier(Material.WOODEN_PICKAXE));
        assertEquals(0, HarvestUtil.pickaxeTier(Material.GOLDEN_PICKAXE));
        assertEquals(1, HarvestUtil.pickaxeTier(Material.STONE_PICKAXE));
        assertEquals(1, HarvestUtil.pickaxeTier(Material.COPPER_PICKAXE));
        assertEquals(2, HarvestUtil.pickaxeTier(Material.IRON_PICKAXE));
        assertEquals(3, HarvestUtil.pickaxeTier(Material.DIAMOND_PICKAXE));
        assertEquals(4, HarvestUtil.pickaxeTier(Material.NETHERITE_PICKAXE));
        assertEquals(-1, HarvestUtil.pickaxeTier(Material.DIAMOND_AXE));
    }

    @Test
    void oreRequiredTiersMatchVanilla() {
        assertEquals(0, HarvestUtil.requiredTierForOre(Material.COAL_ORE));
        assertEquals(0, HarvestUtil.requiredTierForOre(Material.NETHER_QUARTZ_ORE));
        assertEquals(1, HarvestUtil.requiredTierForOre(Material.IRON_ORE));
        assertEquals(1, HarvestUtil.requiredTierForOre(Material.COPPER_ORE));
        assertEquals(1, HarvestUtil.requiredTierForOre(Material.LAPIS_ORE));
        assertEquals(2, HarvestUtil.requiredTierForOre(Material.GOLD_ORE));
        assertEquals(2, HarvestUtil.requiredTierForOre(Material.DIAMOND_ORE));
        assertEquals(2, HarvestUtil.requiredTierForOre(Material.REDSTONE_ORE));
        assertEquals(2, HarvestUtil.requiredTierForOre(Material.EMERALD_ORE));
        assertEquals(3, HarvestUtil.requiredTierForOre(Material.ANCIENT_DEBRIS));
    }
}
