package com.wynnmountbars.model;

import java.util.Optional;

public enum MountStat {
    SPEED("Speed", 0xFFF5D547),
    ACCELERATION("Acceleration", 0xFF55CCFF),
    JUMP_HEIGHT("Jump Height", 0xFFE8EEF5),
    ALTITUDE("Altitude", 0xFFD9ECFF),
    ENERGY("Energy", 0xFF55E070),
    HANDLING("Handling", 0xFFFF9F43),
    TOUGHNESS("Toughness", 0xFFB2BEC3),
    BOOST("Boost", 0xFFC56CF0),
    TRAINING("Training", 0xFFF39C12);

    private final String displayName;
    private final int barColor;

    MountStat(String displayName, int barColor) {
        this.displayName = displayName;
        this.barColor = barColor;
    }

    public String displayName() {
        return displayName;
    }

    public int barColor() {
        return barColor;
    }

    public static Optional<MountStat> fromName(String rawName) {
        if (rawName == null) {
            return Optional.empty();
        }
        String trimmed = rawName.trim();
        for (MountStat stat : values()) {
            if (stat.displayName.equalsIgnoreCase(trimmed)) {
                return Optional.of(stat);
            }
        }
        return Optional.empty();
    }
}
