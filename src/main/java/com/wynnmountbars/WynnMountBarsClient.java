package com.wynnmountbars;

import com.wynnmountbars.command.MountBarsCommand;
import com.wynnmountbars.config.ModConfig;
import com.wynnmountbars.hud.FeedingTodoHud;
import com.wynnmountbars.hud.MountBarsHud;
import com.wynnmountbars.hud.MountFeederButtonHook;
import com.wynnmountbars.state.MountTracker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;

public final class WynnMountBarsClient implements ClientModInitializer {
    public static final String MOD_ID = "wynnmountbars";
    private static final Identifier HUD_ID = Identifier.fromNamespaceAndPath(MOD_ID, "mount_training_bars");
    private static final Identifier TODO_HUD_ID = Identifier.fromNamespaceAndPath(MOD_ID, "feeding_todo_list");

    private static MountTracker tracker;
    private static Screen pendingScreen;

    @Override
    public void onInitializeClient() {
        ModConfig config = ModConfig.load();
        tracker = new MountTracker(config);
        MountBarsHud hud = new MountBarsHud(tracker);
        FeedingTodoHud todoHud = new FeedingTodoHud(tracker);

        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, HUD_ID, hud);
        HudElementRegistry.attachElementAfter(HUD_ID, TODO_HUD_ID, todoHud);

        // Also show the Feeding TODO overlay cleanly inside container GUIs (Trade Market, Bank, Inventory, Feeder)
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (screen instanceof AbstractContainerScreen<?>) {
                ScreenEvents.afterForeground(screen).register((s, graphics) -> todoHud.renderOnContainerScreen(graphics));
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (pendingScreen != null) {
                Screen toOpen = pendingScreen;
                pendingScreen = null;
                client.gui.setScreen(toOpen);
            }
            tracker.onClientTick(client);
        });

        UseItemCallback.EVENT.register((player, world, hand) -> {
            if (world.isClientSide() && player instanceof LocalPlayer localPlayer) {
                tracker.onPotentialSummonItemUse(localPlayer, player.getItemInHand(hand));
            }
            return InteractionResult.PASS;
        });

        UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
            if (world.isClientSide() && player instanceof LocalPlayer localPlayer) {
                tracker.onPotentialSummonItemUse(localPlayer, player.getItemInHand(hand));
                tracker.silentSync().onPlayerInteraction(localPlayer);
            }
            return InteractionResult.PASS;
        });

        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide() && player instanceof LocalPlayer localPlayer) {
                tracker.onPotentialSummonItemUse(localPlayer, player.getItemInHand(hand));
                tracker.silentSync().onPlayerInteraction(localPlayer);
            }
            return InteractionResult.PASS;
        });

        // Live stat / powerup message listeners (Chat, ActionBar, Title, Subtitle)
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            tracker.onIncomingTextEvent(Minecraft.getInstance(), overlay ? "ActionBar" : "GameChat", message);
        });
        ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) -> {
            tracker.onIncomingTextEvent(Minecraft.getInstance(), "Chat", message);
        });
        ClientReceiveMessageEvents.TITLE.register(title -> {
            tracker.onIncomingTextEvent(Minecraft.getInstance(), "Title", title);
        });
        ClientReceiveMessageEvents.SUBTITLE.register(subtitle -> {
            tracker.onIncomingTextEvent(Minecraft.getInstance(), "Subtitle", subtitle);
        });

        // Inject calculator button & left feeding row overlay into Wynncraft's Mount Feeder screen
        MountFeederButtonHook.register();

        MountBarsCommand.register(tracker, hud, todoHud);
    }

    public static void scheduleScreen(Screen screen) {
        pendingScreen = screen;
    }

    public static MountTracker tracker() {
        return tracker;
    }
}
