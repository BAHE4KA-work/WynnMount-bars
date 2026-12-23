package com.wynnmountbars.state;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wynnmountbars.config.ModConfig;
import org.junit.jupiter.api.Test;

class SilentInventorySyncTest {

    @Test
    void doesNotSuppressScreenOpenWhenNoSilentSyncIsPending() {
        ModConfig cfg = new ModConfig();
        MountTracker tracker = new MountTracker(cfg);
        SilentInventorySync sync = tracker.silentSync();

        assertFalse(sync.isPending());
        assertFalse(sync.isInternalSendActive());
        assertFalse(sync.shouldSuppressScreenOpen(null, 5));
        assertFalse(sync.onContainerContent(null, 5, java.util.List.of()));
        assertFalse(sync.onServerContainerClose(null, 5));
    }

    @Test
    void manualOpenAndPlayerInteractionNeverActivateInternalFlag() {
        ModConfig cfg = new ModConfig();
        MountTracker tracker = new MountTracker(cfg);
        SilentInventorySync sync = tracker.silentSync();

        sync.onManualOpenInventory(null);
        assertFalse(sync.isPending());
        assertFalse(sync.isInternalSendActive());

        sync.onPlayerInteraction(null);
        assertFalse(sync.isPending());
        assertTrue(cfg.autoInventorySync);
    }
}
