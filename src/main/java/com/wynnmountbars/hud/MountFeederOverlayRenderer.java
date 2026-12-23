package com.wynnmountbars.hud;

import com.wynnmountbars.feeding.FeedingMaterial;
import com.wynnmountbars.feeding.MountFeederRowAnalyzer;
import com.wynnmountbars.feeding.MountFeederRowAnalyzer.RowFeedingStatus;
import com.wynnmountbars.feeding.MountFeederRowAnalyzer.StatChange;
import com.wynnmountbars.mixin.AbstractContainerScreenAccessor;
import com.wynnmountbars.util.Loc;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.joml.Matrix3x2fStack;

/**
 * Renders a single-line feeding status bar to the LEFT of each actively feeding mount row
 * inside Wynncraft's Mount Feeder GUI, showing remaining feeding duration and exact stat changes.
 */
public final class MountFeederOverlayRenderer {
    private static final int STRIP_HEIGHT = 16;
    private static final int PAD_X = 5;
    private static final int BG_COLOR = 0xD8161210;
    private static final int BORDER_COLOR = 0xCC8A6A42;
    private static final int BORDER_BREEDING = 0xCCD668B8;
    private static final int DIVIDER_COLOR = 0x668A6A42;
    private static final int TIME_COLOR = 0xFFF5D547;
    private static final int BREEDING_COLOR = 0xFFFF9FF3;
    private static final int BEFORE_COLOR = 0xFFA8A29E;
    private static final int ARROW_COLOR = 0xFF7D756D;
    private static final int AFTER_COLOR = 0xFFF4F1EA;
    private static final int AFTER_MAX_COLOR = 0xFF7BED9F;
    private static final int MUTED_COLOR = 0xFFB0A89F;

    private enum DetailLevel {
        FULL,      // [icon] Spd 10→15 (+5)
        MEDIUM,    // [icon] Spd 10→15
        COMPACT    // [icon] 10→15
    }

    private MountFeederOverlayRenderer() {
    }

    public static void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor graphics) {
        AbstractContainerMenu menu = screen.getMenu();
        if (menu == null || menu.slots.size() < 54) {
            return;
        }

        List<RowFeedingStatus> activeRows = MountFeederRowAnalyzer.analyzeMenu(menu);
        if (activeRows.isEmpty()) {
            return;
        }

        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) screen;
        int leftPos = acc.wynnmountbars$getLeftPos();
        int topPos = acc.wynnmountbars$getTopPos();
        int rightEdge = leftPos - 6;
        int maxAvailableW = rightEdge - 4;
        if (maxAvailableW < 48) {
            return;
        }

        Font font = Minecraft.getInstance().font;

        for (RowFeedingStatus row : activeRows) {
            int slotY = topPos + menu.getSlot(row.mountSlotIndex()).y;
            renderRowStrip(graphics, font, row, rightEdge, slotY, maxAvailableW);
        }
    }

    private static void renderRowStrip(
            GuiGraphicsExtractor g,
            Font font,
            RowFeedingStatus row,
            int rightEdge,
            int slotY,
            int maxAvailableW) {
        String formattedDur = Loc.formatDuration(row.totalRemainingSeconds(), true);
        String timeStr = row.breeding()
                ? Loc.tr("wynnmountbars.feeder.breeding", formattedDur)
                : formattedDur;

        DetailLevel detail = DetailLevel.FULL;
        int contentW = measureStripWidth(font, row, timeStr, detail);
        if (contentW > maxAvailableW) {
            detail = DetailLevel.MEDIUM;
            contentW = measureStripWidth(font, row, timeStr, detail);
        }
        if (contentW > maxAvailableW) {
            detail = DetailLevel.COMPACT;
            contentW = measureStripWidth(font, row, timeStr, detail);
        }

        float scale = 1.0f;
        if (contentW > maxAvailableW) {
            scale = Math.clamp((float) maxAvailableW / (float) contentW, 0.65f, 1.0f);
        }

        int scaledW = Math.round(contentW * scale);
        int scaledH = Math.round(STRIP_HEIGHT * scale);
        int drawX = Math.max(4, rightEdge - scaledW);
        int drawY = slotY + (16 - scaledH) / 2;

        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(drawX, drawY);
        pose.scale(scale, scale);

        // Sleek Wynncraft pill card
        g.fill(0, 0, contentW, STRIP_HEIGHT, BG_COLOR);
        g.outline(0, 0, contentW, STRIP_HEIGHT, row.breeding() ? BORDER_BREEDING : BORDER_COLOR);
        g.fill(1, 1, contentW - 1, 2, 0x2AF2DFB6);

        int cx = PAD_X;
        int textY = 4;
        int iconY = 3;

        // Clock icon + remaining duration
        StatIconRenderer.drawClockIcon(g, cx, iconY, row.breeding() ? BREEDING_COLOR : TIME_COLOR);
        cx += 11;
        g.text(font, timeStr, cx, textY, row.breeding() ? BREEDING_COLOR : TIME_COLOR, true);
        cx += font.width(timeStr);

        if (!row.breeding()) {
            // Vertical divider
            cx += 5;
            g.fill(cx, 3, cx + 1, STRIP_HEIGHT - 3, DIVIDER_COLOR);
            cx += 6;

            List<StatChange> changes = row.statChanges();
            if (changes.isEmpty()) {
                String msg = row.queuedItemCount() > 0
                        ? Loc.tr("wynnmountbars.feeder.limits_maxed")
                        : Loc.tr("wynnmountbars.feeder.feeding_generic");
                g.text(font, msg, cx, textY, row.queuedItemCount() > 0 ? AFTER_MAX_COLOR : MUTED_COLOR, true);
            } else {
                for (int i = 0; i < changes.size(); i++) {
                    if (i > 0) {
                        cx += 6;
                    }
                    StatChange sc = changes.get(i);
                    StatIconRenderer.drawStatIcon(g, sc.stat(), cx, iconY);
                    cx += 11;

                    if (detail != DetailLevel.COMPACT) {
                        String shortName = FeedingMaterial.shortStatName(sc.stat()) + " ";
                        g.text(font, shortName, cx, textY, sc.stat().barColor(), true);
                        cx += font.width(shortName);
                    }

                    String beforeStr = String.valueOf(sc.beforeLimit());
                    String arrowStr = "→";
                    String afterStr = String.valueOf(sc.afterLimit());

                    g.text(font, beforeStr, cx, textY, BEFORE_COLOR, false);
                    cx += font.width(beforeStr);
                    g.text(font, arrowStr, cx, textY, ARROW_COLOR, false);
                    cx += font.width(arrowStr);
                    g.text(font, afterStr, cx, textY, sc.reachedMax() ? AFTER_MAX_COLOR : AFTER_COLOR, true);
                    cx += font.width(afterStr);

                    if (detail == DetailLevel.FULL) {
                        String deltaStr = "(+" + sc.delta() + ")";
                        cx += 2;
                        g.text(font, deltaStr, cx, textY, sc.stat().barColor(), false);
                        cx += font.width(deltaStr);
                    }
                }
            }
        }

        pose.popMatrix();
    }

    private static int measureStripWidth(Font font, RowFeedingStatus row, String timeStr, DetailLevel detail) {
        int w = PAD_X + 11 + font.width(timeStr);
        if (row.breeding()) {
            return w + PAD_X;
        }
        w += 5 + 1 + 6; // divider

        List<StatChange> changes = row.statChanges();
        if (changes.isEmpty()) {
            String msg = row.queuedItemCount() > 0
                    ? Loc.tr("wynnmountbars.feeder.limits_maxed")
                    : Loc.tr("wynnmountbars.feeder.feeding_generic");
            return w + font.width(msg) + PAD_X;
        }

        for (int i = 0; i < changes.size(); i++) {
            if (i > 0) {
                w += 6;
            }
            StatChange sc = changes.get(i);
            w += 11; // 9x9 stat icon + 2px gap
            if (detail != DetailLevel.COMPACT) {
                w += font.width(FeedingMaterial.shortStatName(sc.stat()) + " ");
            }
            w += font.width(sc.beforeLimit() + "→" + sc.afterLimit());
            if (detail == DetailLevel.FULL) {
                w += 2 + font.width("(+" + sc.delta() + ")");
            }
        }
        return w + PAD_X;
    }
}
