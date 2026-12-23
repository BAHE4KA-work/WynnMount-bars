package com.wynnmountbars.hud;

import com.wynnmountbars.feeding.MountFeederDetector;
import com.wynnmountbars.mixin.AbstractContainerScreenAccessor;
import com.wynnmountbars.util.Loc;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;

/**
 * Enhances Wynncraft's Mount Feeder GUI with:
 * 1. A "Calculator" button on the right opening the standalone Feeding & Breeding Calculator screen.
 * 2. Live single-line feeding timers & stat change previews on the left for every feeding mount row.
 */
public final class MountFeederButtonHook {
    private static final int BUTTON_WIDTH = 86;
    private static final int BUTTON_HEIGHT = 20;

    private static final Set<Screen> ATTACHED_SCREENS = Collections.newSetFromMap(new WeakHashMap<>());

    private MountFeederButtonHook() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
                return;
            }
            if (MountFeederDetector.isMountFeeder(containerScreen)) {
                attachToFeeder(client, containerScreen);
            } else {
                // Fallback if Mount Feeder items arrive on the tick after init
                ScreenEvents.afterTick(screen).register(tickedScreen -> {
                    if (!ATTACHED_SCREENS.contains(tickedScreen)
                            && tickedScreen instanceof AbstractContainerScreen<?> cs
                            && MountFeederDetector.isMountFeeder(cs)) {
                        attachToFeeder(client, cs);
                    }
                });
            }
        });
    }

    private static void attachToFeeder(Minecraft client, AbstractContainerScreen<?> containerScreen) {
        if (!ATTACHED_SCREENS.add(containerScreen)) {
            return;
        }

        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) containerScreen;
        int leftPos = acc.wynnmountbars$getLeftPos();
        int topPos = acc.wynnmountbars$getTopPos();
        int imageWidth = acc.wynnmountbars$getImageWidth();

        int btnX = leftPos + imageWidth + 6;
        if (btnX + BUTTON_WIDTH > containerScreen.width - 4) {
            btnX = Math.max(4, leftPos - BUTTON_WIDTH - 6);
        }
        int btnY = Math.clamp(topPos + 16, 4, Math.max(4, containerScreen.height - BUTTON_HEIGHT - 4));

        Button calcButton = Button.builder(
                        Loc.comp("wynnmountbars.feeder.button"),
                        button -> {
                            List<MountFeederDetector.MountEntry> entries =
                                    MountFeederDetector.captureFromFeeder(containerScreen, client.player);
                            client.gui.setScreen(new FeedingCalculatorScreen(entries));
                        })
                .bounds(btnX, btnY, BUTTON_WIDTH, BUTTON_HEIGHT)
                .tooltip(Tooltip.create(Loc.comp("wynnmountbars.feeder.button_tooltip")))
                .build();

        Screens.getWidgets(containerScreen).add(calcButton);

        // Render left-side per-row feeding timers & stat change previews (under tooltips & dragged items)
        ScreenEvents.afterForeground(containerScreen).register((screen, graphics) -> {
            if (screen instanceof AbstractContainerScreen<?> cs) {
                MountFeederOverlayRenderer.render(cs, graphics);
            }
        });
    }
}
