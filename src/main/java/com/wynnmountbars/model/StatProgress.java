package com.wynnmountbars.model;

public record StatProgress(MountStat stat, int current, int cap, int max, float subProgress) {
    public StatProgress(MountStat stat, int current, int cap, int max) {
        this(stat, current, cap, max, 0.0f);
    }

    public boolean isFilled() {
        return cap <= 0 || current >= cap;
    }

    public boolean isUnfilled() {
        return cap > 0 && current < cap;
    }

    public float fraction() {
        if (cap <= 0) {
            return 1.0f;
        }
        float effective = current >= cap ? cap : current + Math.clamp(subProgress, 0.0f, 0.999f);
        return Math.clamp(effective / (float) cap, 0.0f, 1.0f);
    }

    public int percent() {
        return Math.round(fraction() * 100.0f);
    }

    public int remaining() {
        return Math.max(0, cap - current);
    }

    public StatProgress withCurrent(int newCurrent) {
        int clamped = cap > 0 ? Math.clamp(newCurrent, 0, cap) : Math.max(0, newCurrent);
        float nextSub = clamped >= cap ? 0.0f : subProgress;
        return new StatProgress(stat, clamped, cap, max, nextSub);
    }

    public StatProgress withSubProgress(float newSubProgress) {
        if (isFilled()) {
            return this;
        }
        return new StatProgress(stat, current, cap, max, Math.clamp(newSubProgress, 0.0f, 0.999f));
    }
}
