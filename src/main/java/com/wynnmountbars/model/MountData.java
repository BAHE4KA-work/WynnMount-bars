package com.wynnmountbars.model;

import java.util.List;

public record MountData(
        String mountName,
        MountType mountType,
        boolean summonItem,
        int potential,
        int currentEnergy,
        int maxEnergy,
        List<StatProgress> stats) {

    public List<StatProgress> unfilledStats() {
        return stats.stream().filter(StatProgress::isUnfilled).toList();
    }

    public boolean hasUnfilledStats() {
        for (StatProgress stat : stats) {
            if (stat.isUnfilled()) {
                return true;
            }
        }
        return false;
    }

    public int filledCount() {
        int count = 0;
        for (StatProgress stat : stats) {
            if (stat.isFilled()) {
                count++;
            }
        }
        return count;
    }

    public String identityKey() {
        String typeKey = mountType != null ? mountType.name() : "UNKNOWN";
        return typeKey + "|" + mountName + "|" + potential;
    }
}
