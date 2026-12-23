package com.wynnmountbars.hud;

import com.mojang.blaze3d.platform.InputConstants;
import com.wynnmountbars.config.ModConfig;
import com.wynnmountbars.model.MountData;
import com.wynnmountbars.state.MountTracker;
import com.wynnmountbars.util.Loc;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class HudPositionScreen extends Screen {
    private enum DragTarget {
        NONE,
        BARS,
        TODO
    }

    private final MountTracker tracker;
    private final MountBarsHud barsHud;
    private final FeedingTodoHud todoHud;

    private DragTarget dragTarget = DragTarget.NONE;
    private double dragOffsetX;
    private double dragOffsetY;
    private MountBarsHud.PanelBounds lastBarsBounds;
    private FeedingTodoHud.PanelBounds lastTodoBounds;

    public HudPositionScreen(MountTracker tracker, MountBarsHud barsHud, FeedingTodoHud todoHud) {
        super(Loc.comp("wynnmountbars.pos.title"));
        this.tracker = tracker;
        this.barsHud = barsHud;
        this.todoHud = todoHud;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, this.width, this.height, 0x55000000);

        MountData data = tracker.activeMountData()
                .filter(MountData::hasUnfilledStats)
                .orElse(tracker.previewMountData());

        this.lastBarsBounds = barsHud.renderPanel(graphics, this.font, data, true);
        this.lastTodoBounds = todoHud.renderForEditor(graphics, this.font, Minecraft.getInstance().player);

        int centerX = this.width / 2;
        String line1 = Loc.tr("wynnmountbars.pos.hint1");
        String line2 = Loc.tr("wynnmountbars.pos.hint2");
        graphics.centeredText(this.font, line1, centerX, 12, 0xFFF2DFB6);
        graphics.centeredText(this.font, line2, centerX, 24, 0xFFC8C2BA);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.isLeftMouse()) {
            if (lastTodoBounds != null && isInsideTodo(event.x(), event.y(), lastTodoBounds)) {
                dragTarget = DragTarget.TODO;
                dragOffsetX = event.x() - lastTodoBounds.x();
                dragOffsetY = event.y() - lastTodoBounds.y();
                return true;
            }
            if (lastBarsBounds != null && isInsideBars(event.x(), event.y(), lastBarsBounds)) {
                dragTarget = DragTarget.BARS;
                dragOffsetX = event.x() - lastBarsBounds.x();
                dragOffsetY = event.y() - lastBarsBounds.y();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragTarget == DragTarget.BARS && lastBarsBounds != null) {
            int newX = (int) Math.round(event.x() - dragOffsetX);
            int newY = (int) Math.round(event.y() - dragOffsetY);
            applyScreenPosition(newX, newY, lastBarsBounds.scaledWidth(), lastBarsBounds.scaledHeight(), false);
            return true;
        }
        if (dragTarget == DragTarget.TODO && lastTodoBounds != null) {
            int newX = (int) Math.round(event.x() - dragOffsetX);
            int newY = (int) Math.round(event.y() - dragOffsetY);
            applyScreenPosition(newX, newY, lastTodoBounds.scaledWidth(), lastTodoBounds.scaledHeight(), true);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragTarget != DragTarget.NONE && event.isLeftMouse()) {
            dragTarget = DragTarget.NONE;
            tracker.config().save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (verticalAmount != 0.0) {
            ModConfig config = tracker.config();
            float delta = verticalAmount > 0 ? 0.05f : -0.05f;
            if (lastTodoBounds != null && isInsideTodo(mouseX, mouseY, lastTodoBounds)) {
                config.todoScale = Math.round(Math.clamp(config.todoScale + delta, 0.5f, 2.0f) * 100.0f) / 100.0f;
            } else {
                config.scale = Math.round(Math.clamp(config.scale + delta, 0.5f, 2.0f) * 100.0f) / 100.0f;
            }
            config.save();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_R) {
            tracker.config().resetVisuals();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        tracker.config().save();
        super.onClose();
    }

    private void applyScreenPosition(int rawX, int rawY, int scaledW, int scaledH, boolean isTodo) {
        int clampedX = Math.clamp(rawX, 0, Math.max(0, this.width - scaledW));
        int clampedY = Math.clamp(rawY, 0, Math.max(0, this.height - scaledH));

        boolean rightHalf = (clampedX + scaledW / 2) >= (this.width / 2);
        boolean bottomHalf = (clampedY + scaledH / 2) >= (this.height / 2);

        ModConfig.HudAnchor anchor;
        int offX;
        int offY;

        if (!rightHalf && !bottomHalf) {
            anchor = ModConfig.HudAnchor.TOP_LEFT;
            offX = clampedX;
            offY = clampedY;
        } else if (rightHalf && !bottomHalf) {
            anchor = ModConfig.HudAnchor.TOP_RIGHT;
            offX = Math.max(0, this.width - scaledW - clampedX);
            offY = clampedY;
        } else if (!rightHalf) {
            anchor = ModConfig.HudAnchor.BOTTOM_LEFT;
            offX = clampedX;
            offY = Math.max(0, this.height - scaledH - clampedY);
        } else {
            anchor = ModConfig.HudAnchor.BOTTOM_RIGHT;
            offX = Math.max(0, this.width - scaledW - clampedX);
            offY = Math.max(0, this.height - scaledH - clampedY);
        }

        ModConfig config = tracker.config();
        if (isTodo) {
            config.todoAnchor = anchor;
            config.todoOffsetX = offX;
            config.todoOffsetY = offY;
        } else {
            config.anchor = anchor;
            config.offsetX = offX;
            config.offsetY = offY;
        }
    }

    private static boolean isInsideBars(double x, double y, MountBarsHud.PanelBounds b) {
        return x >= b.x() && x <= b.x() + b.scaledWidth() && y >= b.y() && y <= b.y() + b.scaledHeight();
    }

    private static boolean isInsideTodo(double x, double y, FeedingTodoHud.PanelBounds b) {
        return x >= b.x() && x <= b.x() + b.scaledWidth() && y >= b.y() && y <= b.y() + b.scaledHeight();
    }
}
