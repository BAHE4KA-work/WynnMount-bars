package com.wynnmountbars.hud;

import com.wynnmountbars.config.ModConfig;
import com.wynnmountbars.model.MountData;
import com.wynnmountbars.model.MountStat;
import com.wynnmountbars.model.StatProgress;
import com.wynnmountbars.state.MountTracker;
import com.wynnmountbars.util.Loc;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;

public final class MountBarsHud implements HudElement {
    private static final int PADDING_X = 7;
    private static final int PADDING_Y = 6;
    private static final int HEADER_HEIGHT = 14;
    private static final int ROW_HEIGHT = 18;
    private static final int BAR_HEIGHT = 5;

    private static final int BG_COLOR = 0xCC161210;
    private static final int BORDER_COLOR = 0xCC8A6A42;
    private static final int INNER_HIGHLIGHT = 0x33F2DFB6;
    private static final int DIVIDER_COLOR = 0x558A6A42;
    private static final int HEADER_TEXT_COLOR = 0xFFF2DFB6;
    private static final int HEADER_BADGE_COLOR = 0xFFB8ADA0;
    private static final int STAT_LABEL_COLOR = 0xFFF4F1EA;
    private static final int VALUE_CURRENT_COLOR = 0xFFACFAC6;
    private static final int VALUE_CAP_COLOR = 0xFFA8A29E;
    private static final int TRACK_BG_COLOR = 0xE6251F1C;
    private static final int TRACK_BORDER_COLOR = 0xAA4A3E35;

    private final MountTracker tracker;
    private final Map<MountStat, Float> animatedFill = new EnumMap<>(MountStat.class);
    private long lastUpdateNanos = System.nanoTime();

    public record PanelBounds(int x, int y, int scaledWidth, int scaledHeight, int unscaledWidth, int unscaledHeight) {
    }

    public MountBarsHud(MountTracker tracker) {
        this.tracker = tracker;
    }

    @Override
    public void update(DeltaTracker deltaTracker) {
        long now = System.nanoTime();
        float dt = Math.clamp((now - lastUpdateNanos) / 1_000_000_000.0f, 0.0f, 0.1f);
        lastUpdateNanos = now;

        MountData data = tracker.displayMountData().orElse(null);
        if (data == null) {
            animatedFill.clear();
            return;
        }

        List<StatProgress> unfilled = data.unfilledStats();
        if (unfilled.isEmpty()) {
            animatedFill.clear();
            return;
        }

        float lerpFactor = 1.0f - (float) Math.exp(-14.0f * dt);
        for (StatProgress sp : unfilled) {
            float target = sp.fraction();
            Float current = animatedFill.get(sp.stat());
            if (current == null || Math.abs(target - current) < 0.002f) {
                animatedFill.put(sp.stat(), target);
            } else {
                animatedFill.put(sp.stat(), current + (target - current) * lerpFactor);
            }
        }

        // Remove filled stats from animation map immediately
        animatedFill.keySet().removeIf(stat -> unfilled.stream().noneMatch(sp -> sp.stat() == stat));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }
        // Position editor renders the panel directly with drag outline
        if (client.gui.screen() instanceof HudPositionScreen) {
            return;
        }
        if (!tracker.shouldRenderHud()) {
            return;
        }

        MountData data = tracker.displayMountData().orElse(null);
        if (data == null) {
            return;
        }
        renderPanel(graphics, client.font, data, false);
    }

    public PanelBounds computeBounds(int screenWidth, int screenHeight, MountData data) {
        ModConfig config = tracker.config();
        List<StatProgress> unfilled = data.unfilledStats();
        int rows = Math.max(1, unfilled.size());

        int unscaledW = config.barWidth + PADDING_X * 2;
        int headerH = config.showHeader ? HEADER_HEIGHT : 0;
        int unscaledH = PADDING_Y * 2 + headerH + rows * ROW_HEIGHT - 2;

        float scale = config.scale;
        int scaledW = Math.max(1, Math.round(unscaledW * scale));
        int scaledH = Math.max(1, Math.round(unscaledH * scale));

        int rawX = switch (config.anchor) {
            case TOP_LEFT, BOTTOM_LEFT -> config.offsetX;
            case TOP_RIGHT, BOTTOM_RIGHT -> screenWidth - scaledW - config.offsetX;
        };
        int rawY = switch (config.anchor) {
            case TOP_LEFT, TOP_RIGHT -> config.offsetY;
            case BOTTOM_LEFT, BOTTOM_RIGHT -> screenHeight - scaledH - config.offsetY;
        };

        int clampedX = Math.clamp(rawX, 0, Math.max(0, screenWidth - scaledW));
        int clampedY = Math.clamp(rawY, 0, Math.max(0, screenHeight - scaledH));

        return new PanelBounds(clampedX, clampedY, scaledW, scaledH, unscaledW, unscaledH);
    }

    public PanelBounds renderPanel(GuiGraphicsExtractor graphics, Font font, MountData data, boolean editHighlight) {
        List<StatProgress> unfilled = data.unfilledStats();
        if (unfilled.isEmpty()) {
            return null;
        }

        ModConfig config = tracker.config();
        PanelBounds bounds = computeBounds(graphics.guiWidth(), graphics.guiHeight(), data);
        int panelW = bounds.unscaledWidth();
        int panelH = bounds.unscaledHeight();
        int barW = config.barWidth;

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(bounds.x(), bounds.y());
        pose.scale(config.scale, config.scale);

        // Card backdrop & Wynncraft-inspired border
        graphics.fill(0, 0, panelW, panelH, BG_COLOR);
        graphics.outline(0, 0, panelW, panelH, editHighlight ? 0xFFF5D547 : BORDER_COLOR);
        graphics.fill(1, 1, panelW - 1, 2, INNER_HIGHLIGHT);

        int cursorY = PADDING_Y;

        if (config.showHeader) {
            String title = data == tracker.previewMountData()
                    ? Loc.tr("wynnmountbars.hud.preview_mount")
                    : data.mountName();
            String badge = Loc.tr("wynnmountbars.hud.remaining", unfilled.size());
            int badgeWidth = font.width(badge);
            int maxTitleWidth = Math.max(20, barW - badgeWidth - 8);
            if (font.width(title) > maxTitleWidth) {
                title = font.plainSubstrByWidth(title, maxTitleWidth - font.width("...")) + "...";
            }

            graphics.text(font, title, PADDING_X, cursorY, HEADER_TEXT_COLOR, true);
            graphics.text(font, badge, PADDING_X + barW - badgeWidth, cursorY, HEADER_BADGE_COLOR, true);

            graphics.fill(PADDING_X, cursorY + 10, PADDING_X + barW, cursorY + 11, DIVIDER_COLOR);
            cursorY += HEADER_HEIGHT;
        }

        for (StatProgress sp : unfilled) {
            int barColor = sp.stat().barColor();
            float fillFraction = animatedFill.getOrDefault(sp.stat(), sp.fraction());

            // Wynncraft PowerUP icon + stat name
            StatIconRenderer.drawStatIcon(graphics, sp.stat(), PADDING_X, cursorY - 1);
            graphics.text(font, sp.stat().displayName(), PADDING_X + 12, cursorY, STAT_LABEL_COLOR, true);

            // Right-aligned current/cap (+ optional percentage)
            String currentStr = String.valueOf(sp.current());
            String capStr = "/" + sp.cap() + (config.showPercentage ? " (" + sp.percent() + "%)" : "");
            int capW = font.width(capStr);
            int curW = font.width(currentStr);
            int rightEdge = PADDING_X + barW;

            graphics.text(font, currentStr, rightEdge - capW - curW, cursorY, VALUE_CURRENT_COLOR, true);
            graphics.text(font, capStr, rightEdge - capW, cursorY, VALUE_CAP_COLOR, true);

            // Progress bar
            int barY = cursorY + 10;
            graphics.fill(PADDING_X, barY, PADDING_X + barW, barY + BAR_HEIGHT, TRACK_BG_COLOR);
            graphics.outline(PADDING_X, barY, barW, BAR_HEIGHT, TRACK_BORDER_COLOR);

            int innerW = barW - 2;
            int fillW = Math.round(innerW * Math.clamp(fillFraction, 0.0f, 1.0f));
            if (fillW == 0 && sp.current() > 0) {
                fillW = 1;
            }
            if (fillW > 0) {
                int fx1 = PADDING_X + 1;
                int fy1 = barY + 1;
                int fx2 = fx1 + fillW;
                int fy2 = barY + BAR_HEIGHT - 1;
                graphics.fill(fx1, fy1, fx2, fy2, barColor);
                graphics.fill(fx1, fy1, fx2, fy1 + 1, blendTowardsWhite(barColor, 0.28f));
                if (fy2 - fy1 >= 3) {
                    graphics.fill(fx1, fy2 - 1, fx2, fy2, blendTowardsBlack(barColor, 0.25f));
                }
            }

            cursorY += ROW_HEIGHT;
        }

        pose.popMatrix();
        return bounds;
    }

    private static int blendTowardsWhite(int argb, float amount) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        r = Math.min(255, Math.round(r + (255 - r) * amount));
        g = Math.min(255, Math.round(g + (255 - g) * amount));
        b = Math.min(255, Math.round(b + (255 - b) * amount));
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    private static int blendTowardsBlack(int argb, float amount) {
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
