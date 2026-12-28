package org.cryptofyre.essentialUtils.util;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FortuneUtilTest {

    @Test
    void oreBonusFortune3MatchesVanillaExpectedAverage() {
        Random rng = new Random(42L);
        int trials = 100_000;
        long total = 0;

        for (int i = 0; i < trials; i++) {
            int drop = FortuneUtil.applyOreBonus(1, 3, rng);
            assertTrue(drop >= 1 && drop <= 4, "Fortune III multiplier must be in [1, 4], got " + drop);
            total += drop;
        }

        double average = (double) total / trials;
        // Vanilla Fortune III expected average = (2*1 + 2 + 3 + 4) / 5 = 2.2
        assertEquals(2.2, average, 0.03);
    }

    @Test
    void uniformBonusMatchesRedstoneBehavior() {
        Random rng = new Random(123L);
        for (int i = 0; i < 1_000; i++) {
            int drop = FortuneUtil.calculateDropCount(Material.REDSTONE_ORE, 3, rng);
            assertTrue(drop >= 4 && drop <= 8, "Redstone Fortune III must be in [4, 8], got " + drop);
        }
    }

    @Test
    void lapisAndCopperUseOreBonusMultiplier() {
        Random rng = new Random(7L);
        int maxLapis = 0;
        int maxCopper = 0;
        for (int i = 0; i < 5_000; i++) {
            int lapis = FortuneUtil.calculateDropCount(Material.LAPIS_ORE, 3, rng);
            int copper = FortuneUtil.calculateDropCount(Material.COPPER_ORE, 3, rng);
            assertTrue(lapis >= 4 && lapis <= 36, "Lapis Fortune III must be in [4, 36], got " + lapis);
            assertTrue(copper >= 2 && copper <= 20, "Copper Fortune III must be in [2, 20], got " + copper);
            maxLapis = Math.max(maxLapis, lapis);
            maxCopper = Math.max(maxCopper, copper);
        }
        assertTrue(maxLapis > 12, "Lapis Fortune III should multiply base drops");
        assertTrue(maxCopper > 8, "Copper Fortune III should multiply base drops");
    }

    @Test
    void ancientDebrisIsNotMultipliedByFortune() {
        Random rng = new Random(99L);
        for (int i = 0; i < 100; i++) {
            assertEquals(1, FortuneUtil.calculateDropCount(Material.ANCIENT_DEBRIS, 3, rng));
            assertEquals(0, FortuneUtil.getOreXP(Material.ANCIENT_DEBRIS, rng));
        }
    }

    @Test
    void xpRangesAndDropMaterialsMatchVanilla() {
        Random rng = new Random(10L);
        for (int i = 0; i < 500; i++) {
            int redstoneXp = FortuneUtil.getOreXP(Material.REDSTONE_ORE, rng);
            assertTrue(redstoneXp >= 1 && redstoneXp <= 5, "Redstone XP must be in [1, 5], got " + redstoneXp);

            int diamondXp = FortuneUtil.getOreXP(Material.DIAMOND_ORE, rng);
            assertTrue(diamondXp >= 3 && diamondXp <= 7, "Diamond XP must be in [3, 7], got " + diamondXp);
        }

        assertEquals(Material.COAL, FortuneUtil.getOreDrop(Material.DEEPSLATE_COAL_ORE));
        assertEquals(Material.LAPIS_LAZULI, FortuneUtil.getOreDrop(Material.DEEPSLATE_LAPIS_ORE));
        assertEquals(Material.RAW_COPPER, FortuneUtil.getOreDrop(Material.COPPER_ORE));
        assertEquals(Material.GOLD_NUGGET, FortuneUtil.getOreDrop(Material.NETHER_GOLD_ORE));
        assertEquals(Material.RAW_GOLD, FortuneUtil.getOreDrop(Material.DEEPSLATE_GOLD_ORE));
    }
}
