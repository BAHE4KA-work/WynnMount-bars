package com.wynnmountbars.state;

import com.wynnmountbars.config.ModConfig;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.item.ItemStack;

/**
 * Periodically sends {@link LocalPlayer#sendOpenInventory()} while riding a mount
 * (when no screen is open by the player), intercepts the server's screen-open packet
 * so no GUI flashes on screen, extracts the refreshed mount items & Mount Training toggle
 * from the container contents packet, and immediately closes the server container cleanly.
 */
public final class SilentInventorySync {
    private static final int INITIAL_DELAY_TICKS = 6;
    private static final int RESPONSE_TIMEOUT_TICKS = 12;
    private static final int INTERACTION_COOLDOWN_TICKS = 20;
    private static final int CLOSED_ID_GRACE_TICKS = 10;

    private final MountTracker tracker;

    private boolean internalSendActive;
    private boolean pending;
    private int sentTick = -1000;
    private int activeContainerId = -1;

    private int recentlyClosedContainerId = -1;
    private int recentlyClosedUntilTick = -1000;

    private int ticksSinceLastSync;
    private int cooldownUntilTick = -1000;

    public SilentInventorySync(MountTracker tracker) {
        this.tracker = tracker;
    }

    public boolean isInternalSendActive() {
        return internalSendActive;
    }

    public boolean isPending() {
        return pending;
    }

    public void onMountStarted(int currentTick) {
        abortActiveSync(Minecraft.getInstance());
        ticksSinceLastSync = 0;
        cooldownUntilTick = currentTick + INITIAL_DELAY_TICKS;
    }

    public void onMountEnded(Minecraft client) {
        abortActiveSync(client);
        ticksSinceLastSync = 0;
        recentlyClosedContainerId = -1;
    }

    /**
     * Called when the player manually opens inventory (presses E) so our silent sync
     * never swallows the player's own inventory/Mount Settings screen.
     */
    public void onManualOpenInventory(LocalPlayer player) {
        if (internalSendActive) {
            return;
        }
        int tick = player != null ? player.tickCount : 0;
        abortActiveSync(Minecraft.getInstance());
        cooldownUntilTick = Math.max(cooldownUntilTick, tick + INTERACTION_COOLDOWN_TICKS);
    }

    /**
     * Called when the player interacts with a block/entity (e.g. NPC, chest, Mount Feeder)
     * so an expected server GUI is never mistaken for a silent inventory sync response.
     */
    public void onPlayerInteraction(LocalPlayer player) {
        int tick = player != null ? player.tickCount : 0;
        abortActiveSync(Minecraft.getInstance());
        cooldownUntilTick = Math.max(cooldownUntilTick, tick + INTERACTION_COOLDOWN_TICKS);
    }

    public void onClientTick(Minecraft client, boolean ridingMount, boolean hasUnfilledStats) {
        LocalPlayer player = client.player;
        if (player == null || client.level == null) {
            resetAll();
            return;
        }

        int nowTick = player.tickCount;

        if (recentlyClosedContainerId != -1 && nowTick > recentlyClosedUntilTick) {
            recentlyClosedContainerId = -1;
        }

        // If player opened any GUI themselves, immediately abort any pending silent sync
        if (client.gui.screen() != null) {
            if (pending) {
                abortActiveSync(client);
            }
            ticksSinceLastSync = 0;
            return;
        }

        // Timeout protection in case server drops or ignores OPEN_INVENTORY
        if (pending && (nowTick - sentTick) >= RESPONSE_TIMEOUT_TICKS) {
            tracker.debugLog(client, "Silent inventory sync timed out; cleaning up");
            abortActiveSync(client);
        }

        ModConfig config = tracker.config();
        // Auto-sync ONLY when mounted, Mount Training is enabled, AND at least 1 stat can still be trained
        if (!config.modEnabled
                || !config.autoInventorySync
                || !ridingMount
                || !config.mountTrainingEnabled
                || !hasUnfilledStats) {
            if (pending) {
                abortActiveSync(client);
            }
            ticksSinceLastSync = 0;
            return;
        }

        if (pending || nowTick < cooldownUntilTick) {
            return;
        }

        // Never send while another server container is active
        if (player.containerMenu != player.inventoryMenu) {
            return;
        }

        ticksSinceLastSync++;
        int interval = Math.max(10, config.autoSyncIntervalTicks);
        if (ticksSinceLastSync >= interval) {
            ticksSinceLastSync = 0;
            sendSilentOpenInventory(client, player);
        }
    }

    private void sendSilentOpenInventory(Minecraft client, LocalPlayer player) {
        if (client.getConnection() == null) {
            return;
        }
        pending = true;
        sentTick = player.tickCount;
        activeContainerId = -1;

        internalSendActive = true;
        try {
            player.sendOpenInventory();
        } finally {
            internalSendActive = false;
        }
        tracker.debugLog(client, "Sent silent OPEN_INVENTORY sync");
    }

    /**
     * Called from ClientPacketListenerMixin on handleOpenScreen / handleMountScreenOpen
     * (after ensureRunningOnSameThread). Returns true if the screen open must be suppressed.
     */
    public boolean shouldSuppressScreenOpen(Minecraft client, int containerId) {
        if (!pending) {
            return false;
        }
        if (client.gui.screen() != null) {
            abortActiveSync(client);
            return false;
        }
        if (client.player != null && client.player.containerMenu != client.player.inventoryMenu) {
            abortActiveSync(client);
            return false;
        }
        activeContainerId = containerId;
        tracker.debugLog(client, "Suppressed screen open for silent sync (containerId=" + containerId + ")");
        return true;
    }

    /**
     * Called from ClientPacketListenerMixin on handleContainerContent.
     * Returns true if this packet belongs to our hidden container and should be cancelled.
     */
    public boolean onContainerContent(Minecraft client, int containerId, List<ItemStack> items) {
        if (activeContainerId != -1 && containerId == activeContainerId) {
            tracker.onSilentSyncItems(client, items);
            finishAndCloseContainer(client, containerId);
            return true;
        }

        if (recentlyClosedContainerId != -1 && containerId == recentlyClosedContainerId) {
            tracker.onSilentSyncItems(client, items);
            return true;
        }

        // If server refreshed player inventory (containerId == 0) while a silent sync is in flight,
        // ingest the fresh items immediately, but KEEP pending=true in case a follow-up OpenScreen arrives next.
        if (pending && activeContainerId == -1 && containerId == 0) {
            tracker.onSilentSyncItems(client, items);
            return false;
        }

        return false;
    }

    /**
     * Called from ClientPacketListenerMixin on handleContainerSetSlot.
     * Returns true if this packet belongs to our hidden container and should be cancelled.
     */
    public boolean onContainerSetSlot(Minecraft client, int containerId, ItemStack stack) {
        if (activeContainerId != -1 && containerId == activeContainerId) {
            tracker.onSilentSyncSingleItem(client, stack);
            return true;
        }
        if (recentlyClosedContainerId != -1 && containerId == recentlyClosedContainerId) {
            tracker.onSilentSyncSingleItem(client, stack);
            return true;
        }
        return false;
    }

    /**
     * Called from ClientPacketListenerMixin on handleContainerClose.
     * Returns true if this close packet belongs to our hidden container and should be cancelled.
     */
    public boolean onServerContainerClose(Minecraft client, int containerId) {
        if (activeContainerId != -1 && containerId == activeContainerId) {
            pending = false;
            activeContainerId = -1;
            return true;
        }
        if (recentlyClosedContainerId != -1 && containerId == recentlyClosedContainerId) {
            recentlyClosedContainerId = -1;
            return true;
        }
        return false;
    }

    private void finishAndCloseContainer(Minecraft client, int containerId) {
        int nowTick = client.player != null ? client.player.tickCount : 0;
        pending = false;
        activeContainerId = -1;
        recentlyClosedContainerId = containerId;
        recentlyClosedUntilTick = nowTick + CLOSED_ID_GRACE_TICKS;

        sendContainerClose(client, containerId);
    }

    private void abortActiveSync(Minecraft client) {
        int toClose = activeContainerId;
        pending = false;
        activeContainerId = -1;
        if (toClose != -1) {
            int nowTick = (client != null && client.player != null) ? client.player.tickCount : 0;
            recentlyClosedContainerId = toClose;
            recentlyClosedUntilTick = nowTick + CLOSED_ID_GRACE_TICKS;
            sendContainerClose(client, toClose);
        }
    }

    private static void sendContainerClose(Minecraft client, int containerId) {
        if (client == null) {
            return;
        }
        ClientPacketListener conn = client.getConnection();
        if (conn != null) {
            conn.send(new ServerboundContainerClosePacket(containerId));
        }
    }

    private void resetAll() {
        internalSendActive = false;
        pending = false;
        activeContainerId = -1;
        recentlyClosedContainerId = -1;
        ticksSinceLastSync = 0;
    }
}
