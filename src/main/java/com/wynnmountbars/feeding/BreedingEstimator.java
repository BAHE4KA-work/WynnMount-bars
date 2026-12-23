package com.wynnmountbars.feeding;

import java.util.Arrays;
import java.util.SplittableRandom;

/**
 * Wynncraft 2.2 Mount Breeding Estimator (Monte Carlo simulation ported from ReverseMounts / wynn.azael.moe).
 * Predicts offspring stat starting levels (val), limits (lim), genetic maxes (max),
 * energy pool, and total Potential from two parent mounts.
 */
public final class BreedingEstimator {
    public static final int STAT_COUNT = FeedingMaterial.STAT_COUNT;
    public static final int DEFAULT_RUNS = 5000;
    public static final double MIN_AVG_LIMIT_TO_BREED = 20.0;
    public static final long BREEDING_DURATION_SECONDS = 6L * 3600L; // 6 hours

    public record ParentInput(
            int[] values,
            int[] limits,
            int[] maxes,
            int energyValue,
            int energyMax) {

        public ParentInput {
            values = Arrays.copyOf(values, STAT_COUNT);
            limits = Arrays.copyOf(limits, STAT_COUNT);
            maxes = Arrays.copyOf(maxes, STAT_COUNT);
        }

        public double averageLimit() {
            int sum = 0;
            for (int v : limits) {
                sum += v;
            }
            return sum / (double) STAT_COUNT;
        }

        public int totalPotential() {
            int sum = 0;
            for (int m : maxes) {
                sum += m;
            }
            return sum;
        }

        public boolean meetsBreedingMinimum() {
            return averageLimit() >= MIN_AVG_LIMIT_TO_BREED;
        }
    }

    public record DistributionSummary(int min, int p25, int mean, int p75, int max, double stdDev) {
    }

    public record StatForecast(
            DistributionSummary val,
            DistributionSummary lim,
            DistributionSummary max) {
    }

    public record BreedingForecast(
            int runs,
            DistributionSummary potential,
            DistributionSummary energyMax,
            DistributionSummary energyValue,
            StatForecast[] stats,
            double parentAAvgLimit,
            double parentBAvgLimit,
            boolean readyToBreed) {
    }

    private BreedingEstimator() {
    }

    public static BreedingForecast simulate(ParentInput parentA, ParentInput parentB, int runs, long seed) {
        int n = Math.clamp(runs, 100, 50_000);
        SplittableRandom rng = new SplittableRandom(seed);

        int[] potSamples = new int[n];
        int[] engMaxSamples = new int[n];
        int[] engValSamples = new int[n];
        int[][] valSamples = new int[STAT_COUNT][n];
        int[][] limSamples = new int[STAT_COUNT][n];
        int[][] maxSamples = new int[STAT_COUNT][n];

        for (int r = 0; r < n; r++) {
            int totalPot = 0;

            for (int s = 0; s < STAT_COUNT; s++) {
                int aVal = parentA.values()[s];
                int bVal = parentB.values()[s];
                int aLim = parentA.limits()[s];
                int bLim = parentB.limits()[s];

                long avgLim = Math.round((aLim + bLim) / 2.0);
                int lim = (int) Math.max(1L, avgLim + simVal(rng, 9.7, 3.4, -1, 20));
                int max = (int) Math.max(lim, avgLim + simVal(rng, 29.0, 11.0, 5, 69));
                int val = Math.max(aVal, bVal) + simVal(rng, 0.6, 2.1, -13, 6);
                val = Math.clamp(val, 0, max);

                valSamples[s][r] = val;
                limSamples[s][r] = lim;
                maxSamples[s][r] = max;
                totalPot += max;
            }

            int energyMax = Math.max(parentA.energyMax(), parentB.energyMax())
                    + simVal(rng, 1.0, 2.6, 0, 13);
            int avgEnergyVal = (int) Math.round((parentA.energyValue() + parentB.energyValue()) / 2.0);
            int energyVal = Math.clamp(avgEnergyVal + simVal(rng, 0.0, 25.0, -120, 20), 0, Math.max(0, energyMax));

            potSamples[r] = totalPot;
            engMaxSamples[r] = energyMax;
            engValSamples[r] = energyVal;
        }

        StatForecast[] statForecasts = new StatForecast[STAT_COUNT];
        for (int s = 0; s < STAT_COUNT; s++) {
            statForecasts[s] = new StatForecast(
                    summarize(valSamples[s]),
                    summarize(limSamples[s]),
                    summarize(maxSamples[s]));
        }

        double avgA = parentA.averageLimit();
        double avgB = parentB.averageLimit();
        boolean ready = avgA >= MIN_AVG_LIMIT_TO_BREED || avgB >= MIN_AVG_LIMIT_TO_BREED;

        return new BreedingForecast(
                n,
                summarize(potSamples),
                summarize(engMaxSamples),
                summarize(engValSamples),
                statForecasts,
                avgA,
                avgB,
                ready);
    }

    /**
     * Wynncraft potential tier color (matching Wynntils POTENTIAL_COLOR_MAP).
     */
    public static int potentialColor(int potential) {
        if (potential >= 1500) {
            return 0xFF55FFFF; // Aqua
        }
        if (potential >= 1185) {
            return 0xFF55FF55; // Green
        }
        if (potential >= 870) {
            return 0xFFFFFF55; // Yellow
        }
        if (potential >= 555) {
            return 0xFFFFAA00; // Gold
        }
        return 0xFFFF5555; // Red
    }

    private static int simVal(SplittableRandom rng, double mean, double std, int min, int max) {
        for (int attempt = 0; attempt < 64; attempt++) {
            int sample = (int) Math.round(nextGaussian(rng, mean, std));
            if (sample >= min && sample <= max) {
                return sample;
            }
        }
        return Math.clamp((int) Math.round(mean), min, max);
    }

    private static double nextGaussian(SplittableRandom rng, double mean, double std) {
        double u = rng.nextDouble();
        while (u <= 1e-12) {
            u = rng.nextDouble();
        }
        double v = rng.nextDouble();
        return mean + std * Math.sqrt(-2.0 * Math.log(u)) * Math.cos(2.0 * Math.PI * v);
    }

    private static DistributionSummary summarize(int[] samples) {
        int n = samples.length;
        if (n == 0) {
            return new DistributionSummary(0, 0, 0, 0, 0, 0.0);
        }
        int[] sorted = Arrays.copyOf(samples, n);
        Arrays.sort(sorted);

        long sum = 0L;
        for (int v : sorted) {
            sum += v;
        }
        double mean = sum / (double) n;
        double varSum = 0.0;
        for (int v : sorted) {
            double d = v - mean;
            varSum += d * d;
        }
        double sd = Math.round(Math.sqrt(varSum / n) * 10.0) / 10.0;

        int min = sorted[0];
        int max = sorted[n - 1];
        int p25 = sorted[Math.min(n - 1, n / 4)];
        int p75 = sorted[Math.min(n - 1, (3 * n) / 4)];

        return new DistributionSummary(min, p25, (int) Math.round(mean), p75, max, sd);
    }
}
