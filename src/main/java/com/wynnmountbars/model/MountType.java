package com.wynnmountbars.model;

import java.util.Optional;

public enum MountType {
    HORSE("Horse", "Whistle", "Saddle"),
    WYVERN("Wyvern", "Flute", "Reins"),
    ADASAUR("Adasaur", "Ocarina", "Harness");

    private final String displayName;
    private final String summonItemKind;
    private final String mountItemKind;

    MountType(String displayName, String summonItemKind, String mountItemKind) {
        this.displayName = displayName;
        this.summonItemKind = summonItemKind;
        this.mountItemKind = mountItemKind;
    }

    public String displayName() {
        return displayName;
    }

    public String summonItemKind() {
        return summonItemKind;
    }

    public String mountItemKind() {
        return mountItemKind;
    }

    public boolean isSummonKind(String kind) {
        return summonItemKind.equalsIgnoreCase(kind);
    }

    public static Optional<MountType> fromItemKind(String kind) {
        if (kind == null) {
            return Optional.empty();
        }
        for (MountType type : values()) {
            if (type.summonItemKind.equalsIgnoreCase(kind)
                    || type.mountItemKind.equalsIgnoreCase(kind)
                    || type.name().equalsIgnoreCase(kind)) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
