package com.wynnmountbars.feeding;

import com.wynnmountbars.model.MountData;
import com.wynnmountbars.parser.MountLoreParser;
import com.wynnmountbars.parser.TextSanitizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Detects Wynncraft's "Mount Feeder" container GUI and extracts placed mounts
 * alongside any food materials already queued in their feeding trough rows.
 */
public final class MountFeederDetector {
    // Wynncraft custom GUI texture glyph for Mount Feeder (verified against Wynntils & WynnExtras)
    private static final String MOUNT_FEEDER_TITLE_GLYPH = "\uDAFF\uDFED\uE058";
    private static final int[] FEEDER_ROW_SLOTS = {9, 18, 27, 36, 45};
    private static final int MATERIAL_SLOT_OFFSET = 2;
    private static final int MAX_FOOD_COLUMNS = 7;

    public record MountEntry(
            String label,
            MountData mountData,
            List<FeedingMaterial> queuedMaterials,
            boolean fromFeeder) {
    }

    private static List<MountEntry> lastFeederEntries = List.of();

    private MountFeederDetector() {
    }

    public static boolean isMountFeeder(AbstractContainerScreen<?> screen) {
        if (screen == null) {
            return false;
        }
        String rawTitle = screen.getTitle().getString();
        if (rawTitle != null && rawTitle.contains(MOUNT_FEEDER_TITLE_GLYPH)) {
            return true;
        }
        String plainTitle = TextSanitizer.stripToPlain(rawTitle);
        if (plainTitle.toLowerCase().contains("mount feeder")) {
            return true;
        }

        // Structural fallback: 6-row container whose row headers (9,18,27,36,45) contain a Wynncraft mount saddle/reins/harness
        AbstractContainerMenu menu = screen.getMenu();
        if (menu != null && menu.slots.size() >= 54) {
            for (int rowSlot : FEEDER_ROW_SLOTS) {
                ItemStack stack = menu.slots.get(rowSlot).getItem();
                Optional<MountData> parsed = MountLoreParser.parse(stack);
                if (parsed.isPresent() && !parsed.get().summonItem()) {
                    return true;
                }
            }
        }
        return false;
    }

    public static List<MountEntry> captureFromFeeder(AbstractContainerScreen<?> screen, LocalPlayer player) {
        List<MountEntry> result = new ArrayList<>();
        AbstractContainerMenu menu = screen != null ? screen.getMenu() : null;

        if (menu != null && menu.slots.size() >= 54) {
            for (int row = 0; row < FEEDER_ROW_SLOTS.length; row++) {
                int mountSlotIdx = FEEDER_ROW_SLOTS[row];
                ItemStack mountStack = menu.slots.get(mountSlotIdx).getItem();
                Optional<MountData> parsedOpt = MountLoreParser.parse(mountStack);
                if (parsedOpt.isEmpty()) {
                    continue;
                }
                MountData data = parsedOpt.get();
                List<FeedingMaterial> queued = new ArrayList<>();
                for (int col = 0; col < MAX_FOOD_COLUMNS; col++) {
                    int foodSlotIdx = mountSlotIdx + MATERIAL_SLOT_OFFSET + col;
                    if (foodSlotIdx < menu.slots.size()) {
                        Slot foodSlot = menu.slots.get(foodSlotIdx);
                        ItemStack foodStack = foodSlot.getItem();
                        if (foodStack != null && !foodStack.isEmpty()) {
                            FeedingMaterial.identifyByName(foodStack.getHoverName().getString())
                                    .ifPresent(queued::add);
                        }
                    }
                }

                String potSuffix = data.potential() > 0 ? " (" + data.potential() + ")" : "";
                String label = "#" + (row + 1) + " " + data.mountName() + potSuffix;
                result.add(new MountEntry(label, data, List.copyOf(queued), true));
            }
        }

        if (!result.isEmpty()) {
            lastFeederEntries = List.copyOf(result);
        }

        appendInventoryMounts(result, player);
        return result;
    }

    public static List<MountEntry> captureForCommand(LocalPlayer player) {
        List<MountEntry> result = new ArrayList<>(lastFeederEntries);
        appendInventoryMounts(result, player);
        return result;
    }

    private static void appendInventoryMounts(List<MountEntry> result, LocalPlayer player) {
        if (player == null) {
            return;
        }
        Inventory inv = player.getInventory();
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            ItemStack stack = inv.getItem(slot);
            Optional<MountData> parsedOpt = MountLoreParser.parse(stack);
            if (parsedOpt.isEmpty()) {
                continue;
            }
            MountData data = parsedOpt.get();
            boolean duplicate = result.stream()
                    .anyMatch(e -> e.mountData().identityKey().equals(data.identityKey()));
            if (!duplicate) {
                String potSuffix = data.potential() > 0 ? " (" + data.potential() + ")" : "";
                result.add(new MountEntry(data.mountName() + potSuffix, data, List.of(), false));
            }
        }
    }
}
