package com.wynnmountbars.hud;

import com.wynnmountbars.config.ModConfig;
import com.wynnmountbars.config.ModConfig.TodoMaterialEntry;
import com.wynnmountbars.feeding.FeedingMaterial;
import com.wynnmountbars.state.MountTracker;
import com.wynnmountbars.util.Loc;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

/**
 * HUD & container-screen overlay displaying the exported Mount Feeding TODO shopping list
 * with official Wynncraft server resource pack material icons and live inventory progress.
 */
public final class FeedingTodoHud implements HudElement {
    private static final int PADDING_X = 7;
    private static final int PADDING_Y = 6;
    private static final int HEADER_HEIGHT = 15;
    private static final int ROW_HEIGHT = 19;
    private static final int PANEL_WIDTH = 166;

    private static final int BG_COLOR = 0xCC161210;
    private static final int BORDER_COLOR = 0xCC8A6A42;
    private static final int INNER_HIGHLIGHT = 0x33F2DFB6;
    private static final int DIVIDER_COLOR = 0x558A6A42;
    private static final int HEADER_TEXT_COLOR = 0xFFF2DFB6;
    private static final int HEADER_BADGE_COLOR = 0xFFB8ADA0;
    private static final int ITEM_TEXT_COLOR = 0xFFF4F1EA;
    private static final int DONE_TEXT_COLOR = 0xFF7BED9F;
    private static final int COUNT_NEED_COLOR = 0xFFF5D547;
    private static final int COUNT_PARTIAL_COLOR = 0xFFFF9F43;
    private static final int TRACK_BG_COLOR = 0xDD251F1C;

    private static final List<ResolvedTodoItem> PREVIEW_ITEMS = List.of(
            new ResolvedTodoItem(FeedingMaterial.identifyByName("Gold Gem").orElse(null), "Gold Gem", 1, 2),
            new ResolvedTodoItem(FeedingMaterial.identifyByName("Willow Plank").orElse(null), "Willow Plank", 1, 1),
            new ResolvedTodoItem(FeedingMaterial.identifyByName("Oat String").orElse(null), "Oat String", 0, 2));

    private final MountTracker tracker;

    public record PanelBounds(int x, int y, int scaledWidth, int scaledHeight, int unscaledWidth, int unscaledHeight) {
    }

    private record ResolvedTodoItem(FeedingMaterial material, String name, int owned, int required) {
        boolean isDone() {
            return required > 0 && owned >= required;
        }

        float fraction() {
            if (required <= 0) {
                return 1.0f;
            }
            return Math.clamp((float) owned / (float) required, 0.0f, 1.0f);
        }
    }

    public FeedingTodoHud(MountTracker tracker) {
        this.tracker = tracker;
    }

    public boolean shouldRender() {
        ModConfig cfg = tracker.config();
        return cfg.modEnabled && cfg.todoVisible && cfg.todoItems != null && !cfg.todoItems.isEmpty();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null) {
            return;
        }
        // Position editor draws its own highlighted copy; container screens draw via afterForeground
        if (client.gui.screen() != null) {
            return;
        }
        if (!shouldRender()) {
            return;
        }
        renderPanel(graphics, client.font, client.player, false, false);
    }

    public void renderOnContainerScreen(GuiGraphicsExtractor graphics) {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || !shouldRender()) {
            return;
        }
        renderPanel(graphics, client.font, client.player, false, false);
    }

    public PanelBounds renderForEditor(GuiGraphicsExtractor graphics, Font font, LocalPlayer player) {
        return renderPanel(graphics, font, player, true, true);
    }

    public PanelBounds computeBounds(int screenWidth, int screenHeight, int itemCount) {
        ModConfig cfg = tracker.config();
        int rows = Math.max(1, itemCount);
        int unscaledW = PANEL_WIDTH;
        int unscaledH = PADDING_Y * 2 + HEADER_HEIGHT + rows * ROW_HEIGHT - 2;

        float scale = cfg.todoScale;
        int scaledW = Math.max(1, Math.round(unscaledW * scale));
        int scaledH = Math.max(1, Math.round(unscaledH * scale));

        int rawX = switch (cfg.todoAnchor) {
            case TOP_LEFT, BOTTOM_LEFT -> cfg.todoOffsetX;
            case TOP_RIGHT, BOTTOM_RIGHT -> screenWidth - scaledW - cfg.todoOffsetX;
        };
        int rawY = switch (cfg.todoAnchor) {
            case TOP_LEFT, TOP_RIGHT -> cfg.todoOffsetY;
            case BOTTOM_LEFT, BOTTOM_RIGHT -> screenHeight - scaledH - cfg.todoOffsetY;
        };

        int clampedX = Math.clamp(rawX, 0, Math.max(0, screenWidth - scaledW));
        int clampedY = Math.clamp(rawY, 0, Math.max(0, screenHeight - scaledH));

        return new PanelBounds(clampedX, clampedY, scaledW, scaledH, unscaledW, unscaledH);
    }

    private PanelBounds renderPanel(
            GuiGraphicsExtractor g,
            Font font,
            LocalPlayer player,
            boolean editHighlight,
            boolean allowPreview) {
        ModConfig cfg = tracker.config();
        List<ResolvedTodoItem> items = resolveItems(cfg, player, allowPreview);
        if (items.isEmpty()) {
            return null;
        }

        PanelBounds bounds = computeBounds(g.guiWidth(), g.guiHeight(), items.size());
        int panelW = bounds.unscaledWidth();
        int panelH = bounds.unscaledHeight();
        int contentW = panelW - PADDING_X * 2;

        Matrix3x2fStack pose = g.pose();
        pose.pushMatrix();
        pose.translate(bounds.x(), bounds.y());
        pose.scale(cfg.todoScale, cfg.todoScale);

        // Card backdrop & border
        g.fill(0, 0, panelW, panelH, BG_COLOR);
        g.outline(0, 0, panelW, panelH, editHighlight ? 0xFF70D6FF : BORDER_COLOR);
        g.fill(1, 1, panelW - 1, 2, INNER_HIGHLIGHT);

        int cursorY = PADDING_Y;

        // Header
        int doneCount = 0;
        for (ResolvedTodoItem item : items) {
            if (item.isDone()) {
                doneCount++;
            }
        }
        String badge = doneCount + "/" + items.size();
        int badgeW = font.width(badge);
        String rawTitle = (cfg.todoTitle != null && !cfg.todoTitle.isBlank())
                ? Loc.tr("wynnmountbars.todo.title_prefix", cfg.todoTitle)
                : Loc.tr("wynnmountbars.todo.title_default");
        int maxTitleW = Math.max(20, contentW - 14 - badgeW - 6);
        String title = fitText(font, rawTitle, maxTitleW);

        WynnMaterialIconRenderer.drawSummaryFeedIcon(g, PADDING_X, cursorY - 1, 10);
        g.text(font, title, PADDING_X + 13, cursorY, HEADER_TEXT_COLOR, true);
        g.text(font, badge, PADDING_X + contentW - badgeW, cursorY,
                doneCount == items.size() ? DONE_TEXT_COLOR : HEADER_BADGE_COLOR, true);

        g.fill(PADDING_X, cursorY + 11, PADDING_X + contentW, cursorY + 12, DIVIDER_COLOR);
        cursorY += HEADER_HEIGHT;

        // Material rows
        for (ResolvedTodoItem item : items) {
            boolean done = item.isDone();

            WynnMaterialIconRenderer.drawMaterialIcon(g, item.material(), PADDING_X, cursorY, 14);

            String countStr = item.owned() + "/" + item.required();
            int countW = font.width(countStr);
            int rightEdge = PADDING_X + contentW;
            int iconReserve = done ? 10 : 0;

            int nameX = PADDING_X + 17;
            int maxNameW = Math.max(20, rightEdge - countW - iconReserve - nameX - 4);
            String label = fitText(font, item.name(), maxNameW);

            g.text(font, label, nameX, cursorY + 2, done ? DONE_TEXT_COLOR : ITEM_TEXT_COLOR, true);

            if (done) {
                StatIconRenderer.drawCheckIcon(g, rightEdge - countW - 9, cursorY + 2, DONE_TEXT_COLOR);
                g.text(font, countStr, rightEdge - countW, cursorY + 2, DONE_TEXT_COLOR, true);
            } else {
                int cColor = item.owned() > 0 ? COUNT_PARTIAL_COLOR : COUNT_NEED_COLOR;
                g.text(font, countStr, rightEdge - countW, cursorY + 2, cColor, true);
            }

            // Thin 2px progress bar right under each material row
            int barX = nameX;
            int barW = rightEdge - barX;
            int barY = cursorY + 13;
            g.fill(barX, barY, barX + barW, barY + 2, TRACK_BG_COLOR);
            int fillW = Math.round(barW * item.fraction());
            if (fillW > 0) {
                int fillColor = done ? DONE_TEXT_COLOR : COUNT_PARTIAL_COLOR;
                g.fill(barX, barY, barX + fillW, barY + 2, fillColor);
            }

            cursorY += ROW_HEIGHT;
        }

        pose.popMatrix();
        return bounds;
    }

    private static List<ResolvedTodoItem> resolveItems(ModConfig cfg, LocalPlayer player, boolean allowPreview) {
        if (cfg.todoItems == null || cfg.todoItems.isEmpty()) {
            return allowPreview ? PREVIEW_ITEMS : List.of();
        }
        Map<String, Integer> ownedCounts = countInventoryMaterials(player);
        List<ResolvedTodoItem> resolved = new ArrayList<>(cfg.todoItems.size());
        for (TodoMaterialEntry entry : cfg.todoItems) {
            if (entry == null || entry.materialName == null || entry.requiredCount <= 0) {
                continue;
            }
            FeedingMaterial mat = FeedingMaterial.identifyByName(entry.materialName).orElse(null);
            String canonicalName = mat != null ? mat.name() : entry.materialName;
            int owned = ownedCounts.getOrDefault(canonicalName, 0);
            resolved.add(new ResolvedTodoItem(mat, canonicalName, owned, entry.requiredCount));
        }
        return resolved;
    }

    private static Map<String, Integer> countInventoryMaterials(LocalPlayer player) {
        Map<String, Integer> counts = new HashMap<>();
        if (player == null) {
            return counts;
        }
        Inventory inv = player.getInventory();
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inv.getItem(slot);
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            FeedingMaterial.identifyByName(stack.getHoverName().getString())
                    .ifPresent(mat -> counts.merge(mat.name(), stack.getCount(), Integer::sum));
        }
        return counts;
    }

    private static String fitText(Font font, String text, int maxWidth) {
        if (text == null || font.width(text) <= maxWidth) {
            return text == null ? "" : text;
        }
        int dots = font.width("...");
        if (maxWidth <= dots) {
            return "";
        }
        return font.plainSubstrByWidth(text, maxWidth - dots) + "...";
    }
}
