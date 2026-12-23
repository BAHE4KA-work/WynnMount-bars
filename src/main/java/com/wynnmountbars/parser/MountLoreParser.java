package com.wynnmountbars.parser;

import com.wynnmountbars.model.MountData;
import com.wynnmountbars.model.MountStat;
import com.wynnmountbars.model.MountType;
import com.wynnmountbars.model.StatProgress;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

public final class MountLoreParser {
    private static final Pattern MOUNT_NAME_PATTERN = Pattern.compile(
            "^(?<name>.+?)(?:'s?)?\\s+(?<kind>Whistle|Flute|Ocarina|Saddle|Reins|Harness)$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern POTENTIAL_PATTERN = Pattern.compile(
            "^(?<value>\\d+(?:\\.\\d+)?)(?<suffix>[kKmM])?\\s+Potential$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern HEADER_ENERGY_PATTERN = Pattern.compile(
            "^Energy\\s+(?<current>\\d+)\\s*/\\s*(?<cap>\\d+)$",
            Pattern.CASE_INSENSITIVE);

    private static final Pattern STAT_PATTERN = Pattern.compile(
            "^(?<stat>Speed|Acceleration|Jump Height|Altitude|Energy|Handling|Toughness|Boost|Training)\\s+(?<current>\\d+)\\s*/\\s*(?<cap>\\d+)(?:\\s*\\((?<max>\\d+)\\))?(?:\\s*[^A-Za-z0-9]+)?$",
            Pattern.CASE_INSENSITIVE);

    private MountLoreParser() {
    }

    public static Optional<MountData> parse(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }
        ItemLore itemLore = stack.get(DataComponents.LORE);
        if (itemLore == null || itemLore.lines().isEmpty()) {
            return Optional.empty();
        }

        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        String rawName = customName != null ? customName.getString() : stack.getHoverName().getString();

        List<String> rawLines = new ArrayList<>(itemLore.lines().size());
        for (Component line : itemLore.lines()) {
            rawLines.add(line.getString());
        }
        return parse(rawName, rawLines);
    }

    public static Optional<MountData> parse(String rawName, List<String> rawLoreLines) {
        if (rawName == null || rawLoreLines == null || rawLoreLines.isEmpty()) {
            return Optional.empty();
        }

        String plainName = TextSanitizer.stripToPlain(rawName);
        if (plainName.isEmpty()) {
            return Optional.empty();
        }

        String mountName = plainName;
        MountType mountType = null;
        boolean summonItem = false;

        Matcher nameMatcher = MOUNT_NAME_PATTERN.matcher(plainName);
        if (nameMatcher.matches()) {
            mountName = nameMatcher.group("name").trim();
            String kind = nameMatcher.group("kind");
            mountType = MountType.fromItemKind(kind).orElse(null);
            if (mountType != null) {
                summonItem = mountType.isSummonKind(kind);
            }
        }

        int potential = -1;
        int currentEnergy = -1;
        int maxEnergy = -1;
        boolean hasSummonPrompt = false;
        boolean seenStatSection = false;
        boolean seenMountBadge = false;
        Map<MountStat, StatProgress> parsedStats = new EnumMap<>(MountStat.class);

        for (String rawLine : rawLoreLines) {
            if (rawLine == null) {
                continue;
            }
            String plainLine = TextSanitizer.stripToPlain(rawLine);
            if (plainLine.isEmpty()) {
                continue;
            }

            if (plainLine.equalsIgnoreCase("Right-Click to Summon")
                    || plainLine.toLowerCase().contains("right-click to summon")) {
                hasSummonPrompt = true;
                continue;
            }

            if (plainLine.toUpperCase().contains("MOUNT")) {
                seenMountBadge = true;
                if (mountType == null) {
                    if (plainLine.toUpperCase().contains("HORSE")) {
                        mountType = MountType.HORSE;
                    } else if (plainLine.toUpperCase().contains("WYVERN")) {
                        mountType = MountType.WYVERN;
                    } else if (plainLine.toUpperCase().contains("ADASAUR")) {
                        mountType = MountType.ADASAUR;
                    }
                }
            }

            if (potential == -1) {
                Matcher potMatcher = POTENTIAL_PATTERN.matcher(plainLine);
                if (potMatcher.matches()) {
                    potential = parseSuffixedInt(potMatcher.group("value"), potMatcher.group("suffix"));
                    continue;
                }
            }

            // Distinguish header Energy pool ("<meter> Energy 102/227") from the Energy stat ("Energy   10/10 <meter>")
            Matcher headerEnergyMatcher = HEADER_ENERGY_PATTERN.matcher(plainLine);
            if (headerEnergyMatcher.matches()) {
                boolean glyphBefore = TextSanitizer.hasMeterGlyphBefore(rawLine, "Energy");
                boolean glyphAfter = TextSanitizer.hasMeterGlyphAfter(rawLine, "/");
                boolean looksLikeHeaderEnergy = glyphBefore || (!seenStatSection && !glyphAfter);
                if (looksLikeHeaderEnergy && currentEnergy == -1) {
                    currentEnergy = Integer.parseInt(headerEnergyMatcher.group("current"));
                    maxEnergy = Integer.parseInt(headerEnergyMatcher.group("cap"));
                    continue;
                }
            }

            Matcher statMatcher = STAT_PATTERN.matcher(plainLine);
            if (statMatcher.matches()) {
                Optional<MountStat> statOpt = MountStat.fromName(statMatcher.group("stat"));
                if (statOpt.isPresent()) {
                    MountStat stat = statOpt.get();
                    if (stat == MountStat.ENERGY && TextSanitizer.hasMeterGlyphBefore(rawLine, "Energy")) {
                        continue;
                    }
                    int current = Integer.parseInt(statMatcher.group("current"));
                    int cap = Integer.parseInt(statMatcher.group("cap"));
                    int max = statMatcher.group("max") != null
                            ? Integer.parseInt(statMatcher.group("max"))
                            : -1;
                    parsedStats.put(stat, new StatProgress(stat, current, cap, max));
                    seenStatSection = true;
                }
            }
        }

        if (parsedStats.isEmpty()) {
            return Optional.empty();
        }

        // If renamed unusually, accept if lore clearly identifies a mount summon item
        if (!nameMatcher.matches()) {
            if (!hasSummonPrompt && (!seenMountBadge || parsedStats.size() < 4)) {
                return Optional.empty();
            }
            if (hasSummonPrompt) {
                summonItem = true;
            }
        } else if (hasSummonPrompt) {
            summonItem = true;
        }

        if (mountType == null) {
            mountType = parsedStats.containsKey(MountStat.ALTITUDE) ? MountType.WYVERN : MountType.HORSE;
        }

        List<StatProgress> orderedStats = new ArrayList<>(parsedStats.size());
        for (MountStat stat : MountStat.values()) {
            StatProgress progress = parsedStats.get(stat);
            if (progress != null) {
                orderedStats.add(progress);
            }
        }

        return Optional.of(new MountData(
                mountName,
                mountType,
                summonItem,
                potential,
                currentEnergy,
                maxEnergy,
                List.copyOf(orderedStats)));
    }

    private static int parseSuffixedInt(String numberPart, String suffix) {
        double value = Double.parseDouble(numberPart);
        if (suffix != null) {
            if (suffix.equalsIgnoreCase("k")) {
                value *= 1000.0;
            } else if (suffix.equalsIgnoreCase("m")) {
                value *= 1_000_000.0;
            }
        }
        return (int) Math.round(value);
    }
}
