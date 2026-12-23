package com.wynnmountbars.feeding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wynnmountbars.feeding.MountFeedingSolver.FeedingPlan;
import com.wynnmountbars.feeding.MountFeedingSolver.OptimizationMode;
import com.wynnmountbars.model.MountType;
import org.junit.jupiter.api.Test;

class MountFeedingSolverTest {

    @Test
    void catalogContainsAll112MaterialsAndMatchesKnownValues() {
        assertEquals(112, FeedingMaterial.all().size());

        FeedingMaterial copperIngot = FeedingMaterial.identifyByName("§7Copper Ingot").orElseThrow();
        assertEquals(1, copperIngot.tier());
        assertEquals(4, copperIngot.gain(3)); // Energy
        assertEquals(8, copperIngot.gain(5)); // Toughness

        FeedingMaterial birchPlank = FeedingMaterial.identifyByName("Birch Plank [★★★]").orElseThrow();
        assertEquals(10, birchPlank.tier());
        assertEquals(2, birchPlank.gain(0)); // Speed
        assertEquals(8, birchPlank.gain(1)); // Acceleration
        assertEquals(5, birchPlank.gain(5)); // Toughness

        FeedingMaterial cinnabarGem = FeedingMaterial.identifyByName("Cinnabar Gem").orElseThrow();
        assertEquals(115, cinnabarGem.tier());
        assertEquals(13, cinnabarGem.gain(0)); // Speed
        assertEquals(5, cinnabarGem.gain(3));  // Energy
        assertEquals(23, cinnabarGem.gain(7)); // Training
        assertEquals("textures/wynn/economy/mining/gem_cinnabar.png", cinnabarGem.serverTexturePath());

        // Verify Wynncraft server resource pack special slug mappings
        assertEquals("textures/wynn/economy/mining/ingot_void.png",
                FeedingMaterial.identifyByName("Voidstone Ingot").orElseThrow().serverTexturePath());
        assertEquals("textures/wynn/economy/mining/gem_kander.png",
                FeedingMaterial.identifyByName("Kanderstone Gem").orElseThrow().serverTexturePath());
        assertEquals("textures/wynn/economy/farming/string_barley.png",
                FeedingMaterial.identifyByName("Malt String").orElseThrow().serverTexturePath());
        assertEquals("textures/wynn/economy/fishing/oil_ice.png",
                FeedingMaterial.identifyByName("Icefish Oil").orElseThrow().serverTexturePath());
        assertEquals("textures/wynn/economy/fishing/meat_star.png",
                FeedingMaterial.identifyByName("Starfish Meat").orElseThrow().serverTexturePath());
    }

    @Test
    void returnsEmptyPlanWhenAllTargetsAlreadyMet() {
        int[] levels = {10, 10, 12, 10, 18, 10, 10, 15};
        int[] limits = {10, 10, 12, 10, 18, 10, 10, 15};
        int[] targets = {10, 10, 12, 10, 18, 10, 10, 15};

        FeedingPlan plan = MountFeedingSolver.solve(
                MountType.HORSE, levels, limits, targets, OptimizationMode.CURRENT_TIER, -1);

        assertTrue(plan.isEmpty());
        assertEquals(0, plan.totalFeeds());
        assertEquals(10, plan.startingTier());
    }

    @Test
    void coversAllTargetStatsWithMinimumFeedsAtTier10() {
        int[] levels = {10, 10, 10, 10, 10, 10, 10, 10};
        int[] limits = {10, 10, 10, 10, 10, 10, 10, 10};
        // Raise Speed by +10, Jump by +5 -> 1x Barley Grains (+10 Spd, +5 Jmp) is exact optimum (1 feed!)
        int[] targets = {20, 10, 15, 10, 10, 10, 10, 10};

        FeedingPlan plan = MountFeedingSolver.solve(
                MountType.HORSE, levels, limits, targets, OptimizationMode.CURRENT_TIER, -1);

        assertFalse(plan.isEmpty());
        assertEquals(1, plan.totalFeeds());
        assertTrue(plan.combinedMaterials().keySet().stream()
                .anyMatch(m -> m.name().equals("Barley Grains")));
        assertTrue(plan.projectedLimits()[0] >= 20);
        assertTrue(plan.projectedLimits()[2] >= 15);
    }

    @Test
    void multiPhaseOptimizationReducesFeedsOverSingleTierForLargeTargets() {
        int[] levels = {10, 10, 10, 10, 10, 10, 10, 10};
        int[] limits = {10, 10, 10, 10, 10, 10, 10, 10};
        int[] targets = {60, 60, 60, 60, 60, 60, 60, 60};

        FeedingPlan stayTier10 = MountFeedingSolver.solve(
                MountType.WYVERN, levels, limits, targets, OptimizationMode.CURRENT_TIER, -1);
        FeedingPlan multiPhase = MountFeedingSolver.solve(
                MountType.WYVERN, levels, limits, targets, OptimizationMode.MIN_FEEDS, -1);

        // Verify both plans satisfy every target stat
        for (int s = 0; s < FeedingMaterial.STAT_COUNT; s++) {
            assertTrue(stayTier10.projectedLimits()[s] >= targets[s], "Single-tier missed stat " + s);
            assertTrue(multiPhase.projectedLimits()[s] >= targets[s], "Multi-phase missed stat " + s);
        }

        // Unlocking higher tiers should strictly require fewer total feeds than staying at Tier 10
        assertTrue(multiPhase.totalFeeds() < stayTier10.totalFeeds(),
                "Expected multiPhase (" + multiPhase.totalFeeds() + ") < stayTier10 (" + stayTier10.totalFeeds() + ")");
        assertTrue(multiPhase.highestTierUsed() > 10);
    }

    @Test
    void respectsExplicitTierCap() {
        int[] levels = {100, 100, 100, 100, 100, 100, 100, 100};
        int[] limits = {50, 50, 50, 50, 50, 50, 50, 50};
        int[] targets = {80, 80, 80, 80, 80, 80, 80, 80};

        FeedingPlan plan = MountFeedingSolver.solve(
                MountType.HORSE, levels, limits, targets, OptimizationMode.MIN_FEEDS, 40);

        assertTrue(plan.highestTierUsed() <= 40);
        for (FeedingMaterial mat : plan.combinedMaterials().keySet()) {
            assertTrue(mat.tier() <= 40, "Material exceeded tier cap: " + mat.name());
        }
        for (int s = 0; s < FeedingMaterial.STAT_COUNT; s++) {
            assertTrue(plan.projectedLimits()[s] >= targets[s]);
        }
    }
}
