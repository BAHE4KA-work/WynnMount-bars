package com.wynnmountbars.feeding;

import com.wynnmountbars.model.MountStat;
import com.wynnmountbars.model.MountType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Optimal Wynncraft Mount Feeding Calculator.
 * Solves the integer covering problem (minimum number of feeds) to reach user-defined
 * target stat limits, using LP relaxation + multi-start greedy + exact Branch & Bound
 * with optional multi-phase tier unlocking.
 */
public final class MountFeedingSolver {
    private static final int STAT_COUNT = FeedingMaterial.STAT_COUNT;
    private static final long BNB_TIMEOUT_MS = 150L;

    public enum OptimizationMode {
        CURRENT_TIER("wynnmountbars.calc.mode.current_tier"),
        STEP_BY_STEP("wynnmountbars.calc.mode.step_by_step"),
        MIN_FEEDS("wynnmountbars.calc.mode.min_feeds");

        private final String translationKey;

        OptimizationMode(String translationKey) {
            this.translationKey = translationKey;
        }

        public String translationKey() {
            return translationKey;
        }

        public OptimizationMode next() {
            OptimizationMode[] vals = values();
            return vals[(ordinal() + 1) % vals.length];
        }
    }

    public enum PhaseKind {
        STANDARD_TIER,
        TRAIN_UNLOCK,
        FEED_UNLOCK
    }

    public record FeedingPhase(
            PhaseKind kind,
            int tierUsed,
            MountStat unlockStat,
            int targetTier,
            Map<FeedingMaterial, Integer> materialCounts,
            int totalFeeds,
            int[] pointsAdded) {
    }

    public record FeedingPlan(
            List<FeedingPhase> phases,
            Map<FeedingMaterial, Integer> combinedMaterials,
            int totalFeeds,
            int[] totalPointsAdded,
            int[] projectedLimits,
            int startingTier,
            int highestTierUsed,
            long estimatedFeedingSeconds) {

        public boolean isEmpty() {
            return totalFeeds == 0;
        }
    }

    private record TierSolution(Map<FeedingMaterial, Integer> counts, int totalFeeds, int[] pointsAdded) {
    }

    private MountFeedingSolver() {
    }

    public static FeedingPlan solve(
            MountType mountType,
            int[] currentLevelsInput,
            int[] currentLimitsInput,
            int[] targetLimitsInput,
            OptimizationMode mode,
            int tierCap) {
        int[] curLevels = Arrays.copyOf(currentLevelsInput, STAT_COUNT);
        int[] curLimits = Arrays.copyOf(currentLimitsInput, STAT_COUNT);
        int[] targets = Arrays.copyOf(targetLimitsInput, STAT_COUNT);

        int[] remaining = new int[STAT_COUNT];
        int maxTarget = 1;
        for (int s = 0; s < STAT_COUNT; s++) {
            remaining[s] = Math.max(0, targets[s] - curLimits[s]);
            maxTarget = Math.max(maxTarget, targets[s]);
        }

        int startHighestLevel = maxValue(curLevels);
        int startingTier = clampTier(FeedingMaterial.maxUsableTier(startHighestLevel), tierCap);

        if (allZero(remaining)) {
            return new FeedingPlan(
                    List.of(),
                    Map.of(),
                    0,
                    new int[STAT_COUNT],
                    Arrays.copyOf(curLimits, STAT_COUNT),
                    startingTier,
                    startingTier,
                    0L);
        }

        MountStat[] statNames = FeedingMaterial.statsFor(mountType);
        List<FeedingPhase> phases = new ArrayList<>();
        int highestTierUsed = startingTier;

        for (int safety = 0; safety < 24 && !allZero(remaining); safety++) {
            int highestNow = maxValue(curLevels);
            int curTier = clampTier(FeedingMaterial.maxUsableTier(highestNow), tierCap);
            highestTierUsed = Math.max(highestTierUsed, curTier);

            List<FeedingMaterial> cands = prunedCandidates(curTier);
            TierSolution staySol = solveSingleTier(cands, remaining);
            int bestCost = staySol.totalFeeds();

            FeedingPhase bestUnlockPhase = null;
            int[] bestNextLevels = null;
            int[] bestNextRemaining = null;

            List<Integer> unlockTiers = collectUnlockTiers(curTier, maxTarget, tierCap, mode);
            for (int targetTier : unlockTiers) {
                List<FeedingMaterial> nextCands = prunedCandidates(targetTier);

                for (int uIdx = 0; uIdx < STAT_COUNT; uIdx++) {
                    // Only boost a stat up to targetTier if the user's target for that stat allows it
                    if (targets[uIdx] < targetTier) {
                        continue;
                    }
                    int limitGap = Math.max(0, targetTier - curLimits[uIdx]);
                    // If limit already >= targetTier, we just need to train that stat to targetTier (0 feeds!)
                    TierSolution unlockSol;
                    if (limitGap == 0) {
                        unlockSol = new TierSolution(Map.of(), 0, new int[STAT_COUNT]);
                    } else {
                        unlockSol = solveSingleStat(cands, uIdx, limitGap);
                    }
                    if (unlockSol.totalFeeds() == Integer.MAX_VALUE) {
                        continue;
                    }

                    int[] remainAfter = new int[STAT_COUNT];
                    for (int s = 0; s < STAT_COUNT; s++) {
                        remainAfter[s] = Math.max(0, remaining[s] - unlockSol.pointsAdded()[s]);
                    }

                    TierSolution afterSol = solveSingleTier(nextCands, remainAfter);
                    if (afterSol.totalFeeds() == Integer.MAX_VALUE) {
                        continue;
                    }
                    int totalCost = unlockSol.totalFeeds() + afterSol.totalFeeds();
                    if (totalCost < bestCost) {
                        bestCost = totalCost;
                        PhaseKind kind = limitGap == 0 ? PhaseKind.TRAIN_UNLOCK : PhaseKind.FEED_UNLOCK;
                        bestUnlockPhase = new FeedingPhase(
                                kind, curTier, statNames[uIdx], targetTier,
                                unlockSol.counts(), unlockSol.totalFeeds(), unlockSol.pointsAdded());

                        bestNextLevels = Arrays.copyOf(curLevels, STAT_COUNT);
                        bestNextLevels[uIdx] = Math.max(bestNextLevels[uIdx], targetTier);
                        bestNextRemaining = remainAfter;
                    }
                }
            }

            if (bestUnlockPhase == null) {
                phases.add(new FeedingPhase(
                        PhaseKind.STANDARD_TIER, curTier, null, curTier,
                        staySol.counts(), staySol.totalFeeds(), staySol.pointsAdded()));
                break;
            }

            phases.add(bestUnlockPhase);
            for (int s = 0; s < STAT_COUNT; s++) {
                curLimits[s] += bestUnlockPhase.pointsAdded()[s];
            }
            curLevels = bestNextLevels;
            remaining = bestNextRemaining;
        }

        Map<FeedingMaterial, Integer> combined = new LinkedHashMap<>();
        int[] totalPoints = new int[STAT_COUNT];
        int grandTotal = 0;

        for (FeedingPhase phase : phases) {
            highestTierUsed = Math.max(highestTierUsed, phase.tierUsed());
            grandTotal += phase.totalFeeds();
            for (int s = 0; s < STAT_COUNT; s++) {
                totalPoints[s] += phase.pointsAdded()[s];
            }
            for (Map.Entry<FeedingMaterial, Integer> entry : phase.materialCounts().entrySet()) {
                combined.merge(entry.getKey(), entry.getValue(), Integer::sum);
            }
        }

        int[] projected = new int[STAT_COUNT];
        for (int s = 0; s < STAT_COUNT; s++) {
            projected[s] = currentLimitsInput[s] + totalPoints[s];
        }

        long estimatedSeconds = estimateFeedingDurationSeconds(currentLimitsInput, targets, phases);

        return new FeedingPlan(
                List.copyOf(phases),
                combined,
                grandTotal,
                totalPoints,
                projected,
                startingTier,
                highestTierUsed,
                estimatedSeconds);
    }

    private static long estimateFeedingDurationSeconds(
            int[] startLimits, int[] targets, List<FeedingPhase> phases) {
        int[] sim = Arrays.copyOf(startLimits, STAT_COUNT);
        long totalMinutes = 0L;

        for (FeedingPhase phase : phases) {
            for (Map.Entry<FeedingMaterial, Integer> entry : phase.materialCounts().entrySet()) {
                FeedingMaterial mat = entry.getKey();
                int count = entry.getValue();
                for (int i = 0; i < count; i++) {
                    totalMinutes += feedingMinutes(sim);
                    for (int s = 0; s < STAT_COUNT; s++) {
                        int cap = Math.max(targets[s], sim[s]);
                        sim[s] = Math.min(cap, sim[s] + mat.gain(s));
                    }
                }
            }
        }
        return totalMinutes * 60L;
    }

    public static long feedingMinutes(int[] limits) {
        int sum = 0;
        for (int v : limits) {
            sum += v;
        }
        int avgLimit = (sum + STAT_COUNT - 1) / STAT_COUNT;
        if (avgLimit <= 10) {
            return 1L;
        }
        return switch (avgLimit) {
            case 11, 12 -> 5L;
            case 13 -> 15L;
            case 14 -> 30L;
            case 15 -> 60L;
            case 16 -> 120L;
            case 17 -> 180L;
            case 18 -> 240L;
            case 19 -> 300L;
            default -> 360L;
        };
    }

    public static String formatDuration(long totalSeconds) {
        if (totalSeconds <= 0) {
            return "0m";
        }
        long days = totalSeconds / 86400;
        long hours = (totalSeconds % 86400) / 3600;
        long mins = (totalSeconds % 3600) / 60;
        StringBuilder sb = new StringBuilder();
        if (days > 0) {
            sb.append(days).append("d ");
        }
        if (hours > 0) {
            sb.append(hours).append("h ");
        }
        if (mins > 0 || sb.isEmpty()) {
            sb.append(mins).append("m");
        }
        return sb.toString().trim();
    }

    private static List<Integer> collectUnlockTiers(int curTier, int maxTarget, int tierCap, OptimizationMode mode) {
        if (mode == OptimizationMode.CURRENT_TIER) {
            return List.of();
        }
        int maxAllowed = tierCap > 0 ? Math.min(maxTarget, tierCap) : maxTarget;
        List<Integer> tiers = new ArrayList<>();
        for (int t : FeedingMaterial.TIER_THRESHOLDS) {
            if (t > curTier && t <= maxAllowed) {
                tiers.add(t);
                if (mode == OptimizationMode.STEP_BY_STEP) {
                    break;
                }
            }
        }
        return tiers;
    }

    private static int clampTier(int tier, int tierCap) {
        if (tierCap > 0 && tier > tierCap) {
            return FeedingMaterial.maxUsableTier(tierCap);
        }
        return tier;
    }

    private static List<FeedingMaterial> prunedCandidates(int maxTier) {
        List<FeedingMaterial> pool = new ArrayList<>();
        for (FeedingMaterial mat : FeedingMaterial.all()) {
            if (mat.tier() <= maxTier) {
                pool.add(mat);
            }
        }
        List<FeedingMaterial> pruned = new ArrayList<>();
        for (int i = 0; i < pool.size(); i++) {
            FeedingMaterial candidate = pool.get(i);
            boolean dominated = false;
            for (int j = 0; j < pool.size(); j++) {
                if (i != j && dominates(pool.get(j), candidate)) {
                    dominated = true;
                    break;
                }
            }
            if (!dominated) {
                pruned.add(candidate);
            }
        }
        pruned.sort(Comparator.comparingInt(FeedingMaterial::totalGain).reversed());
        return pruned;
    }

    private static boolean dominates(FeedingMaterial a, FeedingMaterial b) {
        boolean strictlyBetter = false;
        for (int s = 0; s < STAT_COUNT; s++) {
            int av = a.gain(s);
            int bv = b.gain(s);
            if (av < bv) {
                return false;
            }
            if (av > bv) {
                strictlyBetter = true;
            }
        }
        return strictlyBetter;
    }

    private static TierSolution solveSingleStat(List<FeedingMaterial> cands, int statIdx, int need) {
        FeedingMaterial best = null;
        int bestGain = 0;
        for (FeedingMaterial mat : cands) {
            int g = mat.gain(statIdx);
            if (g > bestGain) {
                bestGain = g;
                best = mat;
            }
        }
        if (best == null || bestGain <= 0) {
            return new TierSolution(Map.of(), Integer.MAX_VALUE, new int[STAT_COUNT]);
        }
        int count = (need + bestGain - 1) / bestGain;
        Map<FeedingMaterial, Integer> counts = new LinkedHashMap<>();
        counts.put(best, count);
        int[] pts = new int[STAT_COUNT];
        for (int s = 0; s < STAT_COUNT; s++) {
            pts[s] = count * best.gain(s);
        }
        return new TierSolution(counts, count, pts);
    }

    private static TierSolution solveSingleTier(List<FeedingMaterial> cands, int[] needed) {
        int nc = cands.size();
        if (nc == 0 || allZero(needed)) {
            return new TierSolution(Map.of(), 0, new int[STAT_COUNT]);
        }

        int[] maxCoeff = new int[STAT_COUNT];
        for (FeedingMaterial mat : cands) {
            for (int s = 0; s < STAT_COUNT; s++) {
                maxCoeff[s] = Math.max(maxCoeff[s], mat.gain(s));
            }
        }

        int[] solvable = new int[STAT_COUNT];
        for (int s = 0; s < STAT_COUNT; s++) {
            solvable[s] = maxCoeff[s] > 0 ? needed[s] : 0;
        }
        if (allZero(solvable)) {
            return new TierSolution(Map.of(), 0, new int[STAT_COUNT]);
        }

        // 1. LP relaxation + ceiling + post-prune
        double[] lpX = solveLp(cands, solvable);
        int[] lpInt = new int[nc];
        for (int i = 0; i < nc; i++) {
            lpInt[i] = Math.max(0, (int) Math.ceil(lpX[i] - 1e-9));
        }
        postPrune(cands, solvable, lpInt);
        int lpTotal = sum(lpInt);

        // 2. Multi-start greedy + post-prune
        int[] greedyX = multiStartGreedy(cands, solvable);
        int greedyTotal = sum(greedyX);

        int[] bestX = greedyTotal < lpTotal ? greedyX : lpInt;
        int bestTotal = Math.min(greedyTotal, lpTotal);

        // 3. Exact Branch & Bound DFS for small/medium solutions
        if (bestTotal <= 30) {
            BnbContext bnb = new BnbContext(cands, maxCoeff, bestX, bestTotal, System.currentTimeMillis());
            bnb.dfs(0, 0, Arrays.copyOf(solvable, STAT_COUNT));
            bestX = bnb.bestX;
            bestTotal = bnb.bestTotal;
        }

        Map<FeedingMaterial, Integer> counts = new LinkedHashMap<>();
        int[] pts = new int[STAT_COUNT];
        for (int i = 0; i < nc; i++) {
            if (bestX[i] > 0) {
                FeedingMaterial mat = cands.get(i);
                counts.put(mat, bestX[i]);
                for (int s = 0; s < STAT_COUNT; s++) {
                    pts[s] += bestX[i] * mat.gain(s);
                }
            }
        }

        return new TierSolution(counts, bestTotal, pts);
    }

    private static double[] solveLp(List<FeedingMaterial> cands, int[] solvable) {
        int nc = cands.size();
        List<Integer> active = new ArrayList<>();
        for (int s = 0; s < STAT_COUNT; s++) {
            if (solvable[s] > 0) {
                active.add(s);
            }
        }
        int m = active.size();
        if (m == 0) {
            return new double[nc];
        }

        int nv = nc + 2 * m;
        double bigM = 1e9;
        double[][] tab = new double[m + 1][nv + 1];

        for (int i = 0; i < m; i++) {
            int s = active.get(i);
            for (int j = 0; j < nc; j++) {
                tab[i][j] = cands.get(j).gain(s);
            }
            tab[i][nc + i] = -1.0;
            tab[i][nc + m + i] = 1.0;
            tab[i][nv] = solvable[s];
        }

        for (int j = 0; j < nc; j++) {
            tab[m][j] = 1.0;
        }
        for (int i = 0; i < m; i++) {
            tab[m][nc + m + i] = bigM;
        }
        for (int i = 0; i < m; i++) {
            for (int j = 0; j <= nv; j++) {
                tab[m][j] -= bigM * tab[i][j];
            }
        }

        int[] basis = new int[m];
        for (int i = 0; i < m; i++) {
            basis[i] = nc + m + i;
        }

        for (int iter = 0; iter < 500; iter++) {
            int pivCol = -1;
            double pivVal = -1e-9;
            for (int j = 0; j < nv; j++) {
                if (tab[m][j] < pivVal) {
                    pivVal = tab[m][j];
                    pivCol = j;
                }
            }
            if (pivCol < 0) {
                break;
            }
            int pivRow = -1;
            double minRatio = Double.POSITIVE_INFINITY;
            for (int i = 0; i < m; i++) {
                double e = tab[i][pivCol];
                if (e > 1e-9) {
                    double r = tab[i][nv] / e;
                    if (r < minRatio - 1e-12) {
                        minRatio = r;
                        pivRow = i;
                    }
                }
            }
            if (pivRow < 0) {
                break;
            }
            basis[pivRow] = pivCol;
            double piv = tab[pivRow][pivCol];
            for (int j = 0; j <= nv; j++) {
                tab[pivRow][j] /= piv;
            }
            for (int i = 0; i <= m; i++) {
                if (i == pivRow || Math.abs(tab[i][pivCol]) < 1e-12) {
                    continue;
                }
                double f = tab[i][pivCol];
                for (int j = 0; j <= nv; j++) {
                    tab[i][j] -= f * tab[pivRow][j];
                }
            }
        }

        double[] x = new double[nc];
        for (int i = 0; i < m; i++) {
            if (basis[i] < nc) {
                x[basis[i]] = tab[i][nv];
            }
        }
        return x;
    }

    private static int[] multiStartGreedy(List<FeedingMaterial> cands, int[] solvable) {
        int nc = cands.size();
        int[] bestX = greedyRun(cands, solvable, -1);
        int bestTotal = sum(bestX);

        for (int first = 0; first < nc; first++) {
            int useful = 0;
            for (int s = 0; s < STAT_COUNT; s++) {
                useful += Math.min(solvable[s], cands.get(first).gain(s));
            }
            if (useful == 0) {
                continue;
            }
            int[] x = greedyRun(cands, solvable, first);
            int total = sum(x);
            if (total < bestTotal) {
                bestTotal = total;
                bestX = x;
            }
        }
        return bestX;
    }

    private static int[] greedyRun(List<FeedingMaterial> cands, int[] solvable, int forcedFirst) {
        int nc = cands.size();
        int[] rem = Arrays.copyOf(solvable, STAT_COUNT);
        int[] x = new int[nc];

        if (forcedFirst >= 0) {
            x[forcedFirst]++;
            FeedingMaterial mat = cands.get(forcedFirst);
            for (int s = 0; s < STAT_COUNT; s++) {
                rem[s] = Math.max(0, rem[s] - mat.gain(s));
            }
        }

        for (int iter = 0; iter < 2000 && !allZero(rem); iter++) {
            int bestIdx = -1;
            int bestRed = 0;
            for (int mi = 0; mi < nc; mi++) {
                FeedingMaterial mat = cands.get(mi);
                int red = 0;
                for (int s = 0; s < STAT_COUNT; s++) {
                    red += Math.min(rem[s], mat.gain(s));
                }
                if (red > bestRed) {
                    bestRed = red;
                    bestIdx = mi;
                }
            }
            if (bestIdx < 0) {
                break;
            }
            x[bestIdx]++;
            FeedingMaterial chosen = cands.get(bestIdx);
            for (int s = 0; s < STAT_COUNT; s++) {
                rem[s] = Math.max(0, rem[s] - chosen.gain(s));
            }
        }

        postPrune(cands, solvable, x);
        return x;
    }

    private static void postPrune(List<FeedingMaterial> cands, int[] solvable, int[] x) {
        int nc = cands.size();
        int[] surplus = new int[STAT_COUNT];
        for (int mi = 0; mi < nc; mi++) {
            if (x[mi] == 0) {
                continue;
            }
            FeedingMaterial mat = cands.get(mi);
            for (int s = 0; s < STAT_COUNT; s++) {
                surplus[s] += x[mi] * mat.gain(s);
            }
        }
        for (int s = 0; s < STAT_COUNT; s++) {
            surplus[s] -= solvable[s];
        }

        boolean changed = true;
        while (changed) {
            changed = false;
            for (int mi = 0; mi < nc; mi++) {
                if (x[mi] == 0) {
                    continue;
                }
                FeedingMaterial mat = cands.get(mi);
                boolean canRemove = true;
                for (int s = 0; s < STAT_COUNT; s++) {
                    if (surplus[s] < mat.gain(s)) {
                        canRemove = false;
                        break;
                    }
                }
                if (canRemove) {
                    x[mi]--;
                    for (int s = 0; s < STAT_COUNT; s++) {
                        surplus[s] -= mat.gain(s);
                    }
                    changed = true;
                }
            }
        }
    }

    private static final class BnbContext {
        private final List<FeedingMaterial> cands;
        private final int[] maxCoeff;
        private final int[] currentX;
        private final int[] bestX;
        private int bestTotal;
        private final long startMs;
        private final Map<String, Integer> memo = new HashMap<>();

        private BnbContext(List<FeedingMaterial> cands, int[] maxCoeff, int[] initialX, int initialTotal, long startMs) {
            this.cands = cands;
            this.maxCoeff = maxCoeff;
            this.currentX = new int[cands.size()];
            this.bestX = Arrays.copyOf(initialX, initialX.length);
            this.bestTotal = initialTotal;
            this.startMs = startMs;
        }

        private void dfs(int level, int currentTotal, int[] residual) {
            if (System.currentTimeMillis() - startMs > BNB_TIMEOUT_MS) {
                return;
            }
            if (allZero(residual)) {
                if (currentTotal < bestTotal) {
                    bestTotal = currentTotal;
                    System.arraycopy(currentX, 0, bestX, 0, currentX.length);
                }
                return;
            }
            if (level == cands.size()) {
                return;
            }
            if (currentTotal + lowerBound(residual) >= bestTotal) {
                return;
            }

            String key = level + "|" + Arrays.toString(residual);
            Integer memoBest = memo.get(key);
            if (memoBest != null && currentTotal + memoBest >= bestTotal) {
                return;
            }

            int prevBest = bestTotal;
            FeedingMaterial mat = cands.get(level);
            int statMax = 0;
            for (int s = 0; s < STAT_COUNT; s++) {
                int g = mat.gain(s);
                if (g > 0 && residual[s] > 0) {
                    statMax = Math.max(statMax, (residual[s] + g - 1) / g);
                }
            }
            int xMax = Math.min(statMax, bestTotal - currentTotal - 1);
            int[] nextRes = new int[STAT_COUNT];

            for (int xi = 0; xi <= xMax; xi++) {
                currentX[level] = xi;
                for (int s = 0; s < STAT_COUNT; s++) {
                    nextRes[s] = Math.max(0, residual[s] - xi * mat.gain(s));
                }
                dfs(level + 1, currentTotal + xi, nextRes);
            }
            currentX[level] = 0;

            if (bestTotal < prevBest) {
                int diff = bestTotal - currentTotal;
                memo.merge(key, diff, Math::min);
            }
        }

        private int lowerBound(int[] residual) {
            int lb = 0;
            for (int s = 0; s < STAT_COUNT; s++) {
                if (residual[s] > 0 && maxCoeff[s] > 0) {
                    lb = Math.max(lb, (residual[s] + maxCoeff[s] - 1) / maxCoeff[s]);
                }
            }
            return lb;
        }
    }

    private static boolean allZero(int[] arr) {
        for (int v : arr) {
            if (v > 0) {
                return false;
            }
        }
        return true;
    }

    private static int maxValue(int[] arr) {
        int max = 1;
        for (int v : arr) {
            if (v > max) {
                max = v;
            }
        }
        return max;
    }

    private static int sum(int[] arr) {
        int total = 0;
        for (int v : arr) {
            total += v;
        }
        return total;
    }
}
