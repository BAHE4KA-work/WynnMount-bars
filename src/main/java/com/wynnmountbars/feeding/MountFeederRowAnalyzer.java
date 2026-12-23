package com.wynnmountbars.feeding;

import com.wynnmountbars.model.MountData;
import com.wynnmountbars.model.MountStat;
import com.wynnmountbars.model.MountType;
import com.wynnmountbars.model.StatProgress;
import com.wynnmountbars.parser.MountLoreParser;
import com.wynnmountbars.parser.TextSanitizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Analyzes each row of Wynncraft's Mount Feeder to compute remaining feeding time
 * and exact projected stat limit changes for mounts that are currently feeding.
 */
public final class MountFeederRowAnalyzer {
    public static final int[] FEEDER_ROW_SLOTS = {9, 18, 27, 36, 45};
    private static final int MATERIAL_SLOT_OFFSET = 2;
    private static final int MAX_FOOD_COLUMNS = 7;

    private static final Pattern FEEDING_IN_PATTERN = Pattern.compile(
            "Feeding\\s+in\\s+(?:(?<days>\\d+)d\\s*)?(?:(?<hours>\\d+)h\\s*)?(?:(?<minutes>\\d+)m\\s*)?(?:(?<seconds>\\d+)s)?",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern BREEDING_IN_PATTERN = Pattern.compile(
            "Breeding\\s+in\\s+(?:(?<days>\\d+)d\\s*)?(?:(?<hours>\\d+)h\\s*)?(?:(?<minutes>\\d+)m\\s*)?(?:(?<seconds>\\d+)s)?",
            Pattern.CASE_INSENSITIVE);

    public record StatChange(
            MountStat stat,
            int beforeLimit,
            int afterLimit,
            int delta,
            int maxCap,
            boolean reachedMax) {
    }

    public record RowFeedingStatus(
            int rowIndex,
            int mountSlotIndex,
            MountData mount,
            long totalRemainingSeconds,
            boolean breeding,
            int queuedItemCount,
            List<StatChange> statChanges) {
    }

    private MountFeederRowAnalyzer() {
    }

    public static List<RowFeedingStatus> analyzeMenu(AbstractContainerMenu menu) {
        if (menu == null || menu.slots.size() < 54) {
            return List.of();
        }

        List<RowFeedingStatus> results = new ArrayList<>();
        for (int row = 0; row < FEEDER_ROW_SLOTS.length; row++) {
            int mountSlot = FEEDER_ROW_SLOTS[row];
            ItemStack mountStack = menu.slots.get(mountSlot).getItem();
            Optional<MountData> mountOpt = MountLoreParser.parse(mountStack);
            if (mountOpt.isEmpty()) {
                continue;
            }

            List<String> mountLore = extractRawLore(mountStack);
            Long breedingSeconds = parseTimerSeconds(mountLore, BREEDING_IN_PATTERN);
            Long feedingInSeconds = parseTimerSeconds(mountLore, FEEDING_IN_PATTERN);

            List<FeedingMaterial> queued = new ArrayList<>();
            int nonEmptyFoodStacks = 0;
            for (int col = 0; col < MAX_FOOD_COLUMNS; col++) {
                int foodSlot = mountSlot + MATERIAL_SLOT_OFFSET + col;
                if (foodSlot >= menu.slots.size()) {
                    break;
                }
                ItemStack foodStack = menu.slots.get(foodSlot).getItem();
                if (foodStack == null || foodStack.isEmpty()) {
                    continue;
                }
                Optional<FeedingMaterial> mat = FeedingMaterial.identifyByName(foodStack.getHoverName().getString());
                if (mat.isPresent()) {
                    queued.add(mat.get());
                    nonEmptyFoodStacks++;
                    if (feedingInSeconds == null) {
                        feedingInSeconds = parseTimerSeconds(extractRawLore(foodStack), FEEDING_IN_PATTERN);
                    }
                }
            }

            Optional<RowFeedingStatus> status = analyzeRow(
                    row, mountSlot, mountOpt.get(), queued, nonEmptyFoodStacks, feedingInSeconds, breedingSeconds);
            status.ifPresent(results::add);
        }
        return results;
    }

    public static Optional<RowFeedingStatus> analyzeRow(
            int rowIndex,
            int mountSlotIndex,
            MountData mount,
            List<FeedingMaterial> queuedMaterials,
            int queuedItemCount,
            Long currentFeedTimerSeconds,
            Long breedingTimerSeconds) {
        if (mount == null) {
            return Optional.empty();
        }

        if (breedingTimerSeconds != null && breedingTimerSeconds > 0) {
            return Optional.of(new RowFeedingStatus(
                    rowIndex, mountSlotIndex, mount, breedingTimerSeconds, true, 0, List.of()));
        }

        boolean hasFood = queuedMaterials != null && !queuedMaterials.isEmpty();
        boolean hasTimer = currentFeedTimerSeconds != null && currentFeedTimerSeconds > 0;
        if (!hasFood && !hasTimer) {
            return Optional.empty();
        }

        int statCount = FeedingMaterial.STAT_COUNT;
        int[] startLimits = new int[statCount];
        int[] simLimits = new int[statCount];
        int[] maxCaps = new int[statCount];
        int[] rawGains = new int[statCount];
        Arrays.fill(maxCaps, -1);

        for (StatProgress sp : mount.stats()) {
            int idx = FeedingMaterial.statIndex(sp.stat());
            startLimits[idx] = sp.cap();
            simLimits[idx] = sp.cap();
            if (sp.max() > 0) {
                maxCaps[idx] = Math.max(sp.max(), sp.cap());
            }
        }

        long totalSeconds = 0L;
        if (hasFood) {
            for (int i = 0; i < queuedMaterials.size(); i++) {
                FeedingMaterial mat = queuedMaterials.get(i);
                if (i == 0 && hasTimer) {
                    totalSeconds += currentFeedTimerSeconds;
                } else {
                    totalSeconds += MountFeedingSolver.feedingMinutes(simLimits) * 60L;
                }
                for (int s = 0; s < statCount; s++) {
                    int gain = mat.gain(s);
                    if (gain > 0) {
                        rawGains[s] += gain;
                        int next = simLimits[s] + gain;
                        if (maxCaps[s] > 0) {
                            next = Math.min(maxCaps[s], next);
                        }
                        simLimits[s] = next;
                    }
                }
            }
        } else {
            totalSeconds = currentFeedTimerSeconds;
        }

        MountType type = mount.mountType() != null ? mount.mountType() : MountType.HORSE;
        MountStat[] statOrder = FeedingMaterial.statsFor(type);
        List<StatChange> changes = new ArrayList<>();

        for (int s = 0; s < statCount; s++) {
            int delta = simLimits[s] - startLimits[s];
            if (delta > 0) {
                boolean reachedMax = maxCaps[s] > 0 && simLimits[s] >= maxCaps[s];
                changes.add(new StatChange(
                        statOrder[s], startLimits[s], simLimits[s], delta, maxCaps[s], reachedMax));
            }
        }

        return Optional.of(new RowFeedingStatus(
                rowIndex,
                mountSlotIndex,
                mount,
                totalSeconds,
                false,
                Math.max(queuedItemCount, hasFood ? queuedMaterials.size() : 0),
                List.copyOf(changes)));
    }

    public static Long parseFeedingTimerSeconds(List<String> rawLoreLines) {
        return parseTimerSeconds(rawLoreLines, FEEDING_IN_PATTERN);
    }

    public static Long parseBreedingTimerSeconds(List<String> rawLoreLines) {
        return parseTimerSeconds(rawLoreLines, BREEDING_IN_PATTERN);
    }

    private static Long parseTimerSeconds(List<String> rawLoreLines, Pattern pattern) {
        if (rawLoreLines == null || rawLoreLines.isEmpty()) {
            return null;
        }
        for (String raw : rawLoreLines) {
            String plain = TextSanitizer.stripToPlain(raw);
            if (plain.isEmpty()) {
                continue;
            }
            Matcher matcher = pattern.matcher(plain);
            if (!matcher.find()) {
                continue;
            }
            long days = parsePart(matcher.group("days"));
            long hours = parsePart(matcher.group("hours"));
            long minutes = parsePart(matcher.group("minutes"));
            long seconds = parsePart(matcher.group("seconds"));
            long total = days * 86400L + hours * 3600L + minutes * 60L + seconds;
            if (total > 0) {
                return total;
            }
        }
        return null;
    }

    public static String formatRemainingCompact(long totalSeconds) {
        if (totalSeconds <= 0) {
            return "0s";
        }
        long days = totalSeconds / 86400L;
        long hours = (totalSeconds % 86400L) / 3600L;
        long mins = (totalSeconds % 3600L) / 60L;
        long secs = totalSeconds % 60L;

        if (days > 0) {
            return hours > 0 ? days + "d " + hours + "h" : days + "d";
        }
        if (hours > 0) {
            return mins > 0 ? hours + "h " + mins + "m" : hours + "h";
        }
        if (mins > 0) {
            return secs > 0 ? mins + "m " + secs + "s" : mins + "m";
        }
        return secs + "s";
    }

    private static long parsePart(String group) {
        return group == null ? 0L : Long.parseLong(group);
    }

    private static List<String> extractRawLore(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return List.of();
        }
        ItemLore itemLore = stack.get(DataComponents.LORE);
        if (itemLore == null || itemLore.lines().isEmpty()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>(itemLore.lines().size());
        for (Component c : itemLore.lines()) {
            lines.add(c.getString());
        }
        return lines;
    }
}
