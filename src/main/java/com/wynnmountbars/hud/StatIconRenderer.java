package com.wynnmountbars.hud;

import com.wynnmountbars.feeding.FeedingMaterial;
import com.wynnmountbars.model.MountStat;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Renders crisp Wynncraft-style pixel-art icons (9x9) for mount stats, timers, status badges,
 * and maps Wynncraft feeding materials to recognizable Minecraft item icons.
 */
public final class StatIconRenderer {
    private static final Map<String, ItemStack> MATERIAL_ICON_CACHE = new ConcurrentHashMap<>();

    private StatIconRenderer() {
    }

    /**
     * Draws a crisp 9x9 pixel-art icon for the given MountStat matching Wynncraft's PowerUP shapes & colors.
     */
    public static void drawStatIcon(GuiGraphicsExtractor g, MountStat stat, int x, int y) {
        int c = stat.barColor();
        int hi = lighten(c, 0.35f);
        int sh = darken(c, 0.38f);

        switch (stat) {
            case SPEED -> {
                // Yellow right-pointing speed arrow
                g.fill(x + 1, y + 3, x + 5, y + 6, c);
                g.fill(x + 1, y + 3, x + 5, y + 4, hi);
                g.fill(x + 4, y + 1, x + 5, y + 8, c);
                g.fill(x + 5, y + 2, x + 6, y + 7, c);
                g.fill(x + 6, y + 3, x + 7, y + 6, hi);
                g.fill(x + 7, y + 4, x + 8, y + 5, hi);
            }
            case ACCELERATION -> {
                // Double blue chevrons >>
                drawChevron(g, x + 0, y + 1, c, hi);
                drawChevron(g, x + 4, y + 1, c, hi);
            }
            case JUMP_HEIGHT, ALTITUDE -> {
                // White 3-step rising staircase
                g.fill(x + 1, y + 6, x + 8, y + 8, c);
                g.fill(x + 3, y + 4, x + 8, y + 6, c);
                g.fill(x + 5, y + 2, x + 8, y + 4, hi);
                g.fill(x + 1, y + 6, x + 3, y + 7, hi);
                g.fill(x + 3, y + 4, x + 5, y + 5, hi);
                g.fill(x + 5, y + 2, x + 8, y + 3, hi);
            }
            case ENERGY -> {
                // Green lightning bolt
                g.fill(x + 4, y + 1, x + 7, y + 2, hi);
                g.fill(x + 3, y + 2, x + 6, y + 3, hi);
                g.fill(x + 2, y + 3, x + 5, y + 4, c);
                g.fill(x + 2, y + 4, x + 7, y + 5, hi);
                g.fill(x + 4, y + 5, x + 6, y + 6, c);
                g.fill(x + 3, y + 6, x + 5, y + 7, c);
                g.fill(x + 2, y + 7, x + 4, y + 8, sh);
            }
            case HANDLING -> {
                // Orange saddle / steering arc
                g.fill(x + 1, y + 2, x + 3, y + 6, c);
                g.fill(x + 6, y + 2, x + 8, y + 6, c);
                g.fill(x + 2, y + 4, x + 7, y + 6, hi);
                g.fill(x + 2, y + 6, x + 7, y + 7, sh);
                g.fill(x + 1, y + 2, x + 3, y + 3, hi);
                g.fill(x + 6, y + 2, x + 8, y + 3, hi);
            }
            case TOUGHNESS -> {
                // Steel shield
                g.fill(x + 1, y + 1, x + 8, y + 5, c);
                g.fill(x + 2, y + 5, x + 7, y + 7, c);
                g.fill(x + 3, y + 7, x + 6, y + 8, sh);
                g.fill(x + 2, y + 2, x + 4, y + 5, hi);
                g.fill(x + 5, y + 2, x + 7, y + 5, sh);
            }
            case BOOST -> {
                // Purple plus +
                g.fill(x + 3, y + 1, x + 6, y + 8, c);
                g.fill(x + 1, y + 3, x + 8, y + 6, c);
                g.fill(x + 4, y + 2, x + 5, y + 7, hi);
                g.fill(x + 2, y + 4, x + 7, y + 5, hi);
            }
            case TRAINING -> {
                // Amber dumbbell / weight
                g.fill(x + 1, y + 2, x + 3, y + 7, c);
                g.fill(x + 6, y + 2, x + 8, y + 7, c);
                g.fill(x + 3, y + 4, x + 6, y + 5, hi);
                g.fill(x + 1, y + 2, x + 3, y + 3, hi);
                g.fill(x + 6, y + 2, x + 8, y + 3, hi);
                g.fill(x + 1, y + 6, x + 3, y + 7, sh);
                g.fill(x + 6, y + 6, x + 8, y + 7, sh);
            }
        }
    }

    /**
     * Draws a crisp 9x9 clock icon for feeding timers.
     */
    public static void drawClockIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        int face = 0xFF2B241F;
        g.fill(x + 2, y + 1, x + 7, y + 8, color);
        g.fill(x + 1, y + 2, x + 8, y + 7, color);
        g.fill(x + 2, y + 2, x + 7, y + 7, face);
        // Clock hands (12 -> center -> 3)
        g.fill(x + 4, y + 2, x + 5, y + 5, 0xFFFFF4D2);
        g.fill(x + 4, y + 4, x + 7, y + 5, 0xFFF5D547);
    }

    /**
     * Draws a crisp 7x7 green checkmark icon.
     */
    public static void drawCheckIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 1, y + 4, x + 2, y + 6, color);
        g.fill(x + 2, y + 5, x + 3, y + 7, color);
        g.fill(x + 3, y + 4, x + 4, y + 6, color);
        g.fill(x + 4, y + 3, x + 5, y + 5, color);
        g.fill(x + 5, y + 2, x + 6, y + 4, color);
        g.fill(x + 6, y + 1, x + 7, y + 3, color);
    }

    /**
     * Draws a compact 7x7 upward trend arrow icon for stat increases.
     */
    public static void drawUpArrowIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 3, y + 1, x + 4, y + 7, color);
        g.fill(x + 2, y + 2, x + 5, y + 3, color);
        g.fill(x + 1, y + 3, x + 6, y + 4, color);
    }

    /**
     * Draws a compact 7x7 right arrow / tier-up icon.
     */
    public static void drawTierUpIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        g.fill(x + 1, y + 3, x + 6, y + 4, color);
        g.fill(x + 4, y + 2, x + 5, y + 5, color);
        g.fill(x + 3, y + 1, x + 4, y + 2, color);
        g.fill(x + 3, y + 5, x + 4, y + 6, color);
    }

    /**
     * Draws a crisp 9x9 pink heart icon for the Breeding tab & forecast header.
     */
    public static void drawHeartIcon(GuiGraphicsExtractor g, int x, int y, int color) {
        int hi = lighten(color, 0.35f);
        int sh = darken(color, 0.3f);
        g.fill(x + 1, y + 1, x + 4, y + 4, color);
        g.fill(x + 5, y + 1, x + 8, y + 4, color);
        g.fill(x + 0, y + 2, x + 9, y + 5, color);
        g.fill(x + 1, y + 5, x + 8, y + 6, color);
        g.fill(x + 2, y + 6, x + 7, y + 7, sh);
        g.fill(x + 3, y + 7, x + 6, y + 8, sh);
        g.fill(x + 4, y + 8, x + 5, y + 9, sh);
        g.fill(x + 2, y + 2, x + 3, y + 3, hi);
    }

    /**
     * Draws a crisp 5x5 colored stat badge dot (with highlight) for compact multi-stat raise rows.
     */
    public static void drawMiniStatDot(GuiGraphicsExtractor g, MountStat stat, int x, int y) {
        int c = stat.barColor();
        g.fill(x, y + 1, x + 5, y + 4, c);
        g.fill(x + 1, y, x + 4, y + 5, c);
        g.fill(x + 1, y + 1, x + 3, y + 2, lighten(c, 0.35f));
    }

    /**
     * Returns a recognizable vanilla Minecraft ItemStack representing the given Wynncraft feeding material.
     */
    public static ItemStack iconForMaterial(FeedingMaterial material) {
        if (material == null) {
            return new ItemStack(Items.WHEAT);
        }
        return MATERIAL_ICON_CACHE.computeIfAbsent(material.name(), key -> new ItemStack(resolveItem(material)));
    }

    private static Item resolveItem(FeedingMaterial material) {
        String lower = material.name().toLowerCase(Locale.ROOT);
        return switch (material.category()) {
            case INGOT -> {
                if (lower.startsWith("copper")) yield Items.COPPER_INGOT;
                if (lower.startsWith("gold")) yield Items.GOLD_INGOT;
                if (lower.startsWith("sandstone")) yield Items.SANDSTONE;
                if (lower.startsWith("granite")) yield Items.BRICK;
                if (lower.startsWith("cobalt") || lower.startsWith("diamond")) yield Items.DIAMOND;
                if (lower.startsWith("molten") || lower.startsWith("cinnabar")) yield Items.NETHERITE_INGOT;
                if (lower.startsWith("voidstone") || lower.startsWith("dernic")) yield Items.AMETHYST_SHARD;
                yield Items.IRON_INGOT;
            }
            case GEM -> {
                if (lower.startsWith("copper") || lower.startsWith("granite")) yield Items.RAW_COPPER;
                if (lower.startsWith("gold") || lower.startsWith("sandstone")) yield Items.RAW_GOLD;
                if (lower.startsWith("diamond") || lower.startsWith("cobalt")) yield Items.DIAMOND;
                if (lower.startsWith("voidstone") || lower.startsWith("dernic")) yield Items.AMETHYST_SHARD;
                if (lower.startsWith("molten") || lower.startsWith("cinnabar")) yield Items.REDSTONE;
                yield Items.EMERALD;
            }
            case PLANK -> {
                if (lower.startsWith("oak")) yield Items.OAK_PLANKS;
                if (lower.startsWith("birch")) yield Items.BIRCH_PLANKS;
                if (lower.startsWith("spruce") || lower.startsWith("pine")) yield Items.SPRUCE_PLANKS;
                if (lower.startsWith("acacia")) yield Items.ACACIA_PLANKS;
                if (lower.startsWith("jungle") || lower.startsWith("avo")) yield Items.JUNGLE_PLANKS;
                if (lower.startsWith("dark")) yield Items.DARK_OAK_PLANKS;
                if (lower.startsWith("redwood") || lower.startsWith("maple")) yield Items.MANGROVE_PLANKS;
                if (lower.startsWith("sky")) yield Items.WARPED_PLANKS;
                if (lower.startsWith("dernic")) yield Items.CRIMSON_PLANKS;
                yield Items.OAK_PLANKS;
            }
            case PAPER -> Items.PAPER;
            case STRING -> Items.STRING;
            case GRAINS -> Items.WHEAT;
            case OIL -> Items.HONEY_BOTTLE;
            case MEAT -> {
                if (lower.startsWith("salmon") || lower.startsWith("piranha") || lower.startsWith("koi")) {
                    yield Items.SALMON;
                }
                if (lower.startsWith("starfish") || lower.startsWith("gylia")) {
                    yield Items.TROPICAL_FISH;
                }
                yield Items.COD;
            }
        };
    }

    private static void drawChevron(GuiGraphicsExtractor g, int x, int y, int c, int hi) {
        g.fill(x + 0, y + 0, x + 2, y + 1, hi);
        g.fill(x + 1, y + 1, x + 3, y + 2, c);
        g.fill(x + 2, y + 2, x + 4, y + 3, hi);
        g.fill(x + 2, y + 3, x + 4, y + 4, c);
        g.fill(x + 1, y + 4, x + 3, y + 5, c);
        g.fill(x + 0, y + 5, x + 2, y + 6, c);
    }

    private static int lighten(int argb, float amount) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        r = Math.min(255, Math.round(r + (255 - r) * amount));
        g = Math.min(255, Math.round(g + (255 - g) * amount));
        b = Math.min(255, Math.round(b + (255 - b) * amount));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int darken(int argb, float amount) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        r = Math.max(0, Math.round(r * (1.0f - amount)));
        g = Math.max(0, Math.round(g * (1.0f - amount)));
        b = Math.max(0, Math.round(b * (1.0f - amount)));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
