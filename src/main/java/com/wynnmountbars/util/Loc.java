package com.wynnmountbars.util;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Lightweight client localization helper wrapping Minecraft's I18n / translatable components.
 */
public final class Loc {
    private Loc() {
    }

    public static String tr(String key, Object... args) {
        return I18n.get(key, args);
    }

    public static MutableComponent comp(String key, Object... args) {
        return Component.translatable(key, args);
    }

    public static String formatDuration(long totalSeconds, boolean includeSeconds) {
        if (totalSeconds <= 0) {
            return includeSeconds ? tr("wynnmountbars.time.sec", 0) : tr("wynnmountbars.time.min", 0);
        }
        long days = totalSeconds / 86400L;
        long hours = (totalSeconds % 86400L) / 3600L;
        long mins = (totalSeconds % 3600L) / 60L;
        long secs = totalSeconds % 60L;

        if (days > 0) {
            return hours > 0
                    ? tr("wynnmountbars.time.day", days) + " " + tr("wynnmountbars.time.hour", hours)
                    : tr("wynnmountbars.time.day", days);
        }
        if (hours > 0) {
            return mins > 0
                    ? tr("wynnmountbars.time.hour", hours) + " " + tr("wynnmountbars.time.min", mins)
                    : tr("wynnmountbars.time.hour", hours);
        }
        if (mins > 0) {
            return (includeSeconds && secs > 0)
                    ? tr("wynnmountbars.time.min", mins) + " " + tr("wynnmountbars.time.sec", secs)
                    : tr("wynnmountbars.time.min", mins);
        }
        return includeSeconds ? tr("wynnmountbars.time.sec", secs) : tr("wynnmountbars.time.min", 0);
    }
}
