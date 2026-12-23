package com.wynnmountbars.feeding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wynnmountbars.feeding.BreedingEstimator.BreedingForecast;
import com.wynnmountbars.feeding.BreedingEstimator.ParentInput;
import com.wynnmountbars.feeding.BreedingEstimator.StatForecast;
import org.junit.jupiter.api.Test;

class BreedingEstimatorTest {

    @Test
    void simulatesExpectedStatisticalRangesAndInvariants() {
        int[] valsA = {25, 25, 25, 25, 25, 25, 25, 25};
        int[] limsA = {30, 30, 30, 30, 30, 30, 30, 30};
        int[] maxA = {30, 30, 30, 30, 30, 30, 30, 30};

        int[] valsB = {20, 20, 20, 20, 20, 20, 20, 20};
        int[] limsB = {30, 30, 30, 30, 30, 30, 30, 30};
        int[] maxB = {30, 30, 30, 30, 30, 30, 30, 30};

        ParentInput pA = new ParentInput(valsA, limsA, maxA, 200, 240);
        ParentInput pB = new ParentInput(valsB, limsB, maxB, 180, 220);

        BreedingForecast forecast = BreedingEstimator.simulate(pA, pB, 5000, 123456L);

        assertEquals(5000, forecast.runs());
        assertTrue(forecast.readyToBreed());
        assertEquals(30.0, forecast.parentAAvgLimit(), 0.01);

        // Expected mean per stat: avgLim(30) + 29 = 59 -> total potential ~ 8 * 59 = 472 (within +-15)
        assertTrue(forecast.potential().mean() >= 455 && forecast.potential().mean() <= 490,
                "Unexpected mean potential: " + forecast.potential().mean());
        assertTrue(forecast.potential().min() <= forecast.potential().p25());
        assertTrue(forecast.potential().p25() <= forecast.potential().mean());
        assertTrue(forecast.potential().mean() <= forecast.potential().p75());
        assertTrue(forecast.potential().p75() <= forecast.potential().max());

        for (StatForecast sf : forecast.stats()) {
            // Expected lim mean ~ 30 + 9.7 = 40, val mean ~ max(25,20) + 0.6 = 26
            assertTrue(sf.lim().mean() >= 38 && sf.lim().mean() <= 42);
            assertTrue(sf.val().mean() >= 24 && sf.val().mean() <= 27);
            assertTrue(sf.max().mean() >= sf.lim().mean());
        }
    }

    @Test
    void detectsWhenParentsAreBelowMinimumAverageLimitToBreed() {
        int[] low = {10, 10, 12, 10, 18, 10, 10, 15}; // avg = 11.875 < 20
        ParentInput pA = new ParentInput(low, low, low, 100, 200);
        ParentInput pB = new ParentInput(low, low, low, 100, 200);

        BreedingForecast forecast = BreedingEstimator.simulate(pA, pB, 1000, 777L);
        assertFalse(forecast.readyToBreed());
        assertTrue(forecast.parentAAvgLimit() < BreedingEstimator.MIN_AVG_LIMIT_TO_BREED);
    }

    @Test
    void higherParentLimitsYieldStrictlyHigherExpectedPotential() {
        int[] lowLim = {20, 20, 20, 20, 20, 20, 20, 20};
        int[] highLim = {50, 50, 50, 50, 50, 50, 50, 50};

        BreedingForecast lowForecast = BreedingEstimator.simulate(
                new ParentInput(lowLim, lowLim, lowLim, 150, 220),
                new ParentInput(lowLim, lowLim, lowLim, 150, 220),
                2000,
                99L);

        BreedingForecast highForecast = BreedingEstimator.simulate(
                new ParentInput(highLim, highLim, highLim, 200, 280),
                new ParentInput(highLim, highLim, highLim, 200, 280),
                2000,
                99L);

        assertTrue(highForecast.potential().mean() > lowForecast.potential().mean() + 200);
    }
}
