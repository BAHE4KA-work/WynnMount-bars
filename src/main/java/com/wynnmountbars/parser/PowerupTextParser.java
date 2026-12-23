package com.wynnmountbars.parser;

import com.wynnmountbars.model.MountStat;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure parser for Wynncraft mount training PowerUP / stat level-up messages
 * appearing in chat, actionbar, titles/subtitles, or world floating holograms (TextDisplay / ArmorStand).
 */
public final class PowerupTextParser {
    private static final String STAT_ALTERNATION =
            "Speed|Acceleration|Jump Height|Altitude|Energy|Handling|Toughness|Boost|Training";

    // e.g. "Speed 8/15", "Jump Height: 12/12", "Acceleration - 10 / 15"
    private static final Pattern EXACT_CAPPED_PATTERN = Pattern.compile(
            "(?i)\\b(?<stat>" + STAT_ALTERNATION + ")\\s*[:\\-]?\\s*(?<cur>\\d+)\\s*/\\s*(?<cap>\\d+)\\b");

    // e.g. "Speed Level 8", "Speed Lv. 8", "Speed increased to 8", "Speed leveled up to 8"
    private static final Pattern SET_LEVEL_PATTERN = Pattern.compile(
            "(?i)\\b(?<stat>" + STAT_ALTERNATION + ")\\b.*?(?:(?:level|lvl|lv\\.?)\\s*[:\\-]?\\s*|increased\\s+to\\s+(?:level\\s+|lv\\.?\\s*)?|reached\\s+(?:level\\s+|lv\\.?\\s*)?)(?<lvl>\\d+)\\b");

    // e.g. "+1 Speed", "+2 Jump Height" (excludes "+25% Speed")
    private static final Pattern PREFIX_DELTA_PATTERN = Pattern.compile(
            "(?i)\\+(?<delta>\\d+)(?!\\s*%)\\s+(?<stat>" + STAT_ALTERNATION + ")\\b");

    // e.g. "Speed +1", "Speed (+1)", "Speed increased by 1" (excludes "Speed +25%")
    private static final Pattern SUFFIX_DELTA_PATTERN = Pattern.compile(
            "(?i)\\b(?<stat>" + STAT_ALTERNATION + ")\\s*(?:\\(\\s*\\+(?<delta1>\\d+)(?!\\s*%)\\s*\\)|\\+(?<delta2>\\d+)(?!\\s*%)|increased\\s+by\\s+(?<delta3>\\d+)(?!\\s*%))");

    // e.g. "-2 Energy" (powerup energy cost display — MUST NOT be confused with an Energy stat pickup)
    private static final Pattern NEGATIVE_ENERGY_COST_PATTERN = Pattern.compile(
            "(?i)-\\s*\\d+\\s*Energy\\b");

    // Any stat mention (e.g. "+25% Speed", "Speed Powerup", "Jump Height XP")
    private static final Pattern STAT_MENTION_PATTERN = Pattern.compile(
            "(?i)\\b(?<stat>" + STAT_ALTERNATION + ")\\b");

    public enum UpdateKind {
        EXACT_CAPPED,
        SET_LEVEL,
        DELTA,
        PICKUP_MENTION
    }

    public record ParsedStatEvent(UpdateKind kind, MountStat stat, int value, int cap) {
    }

    private PowerupTextParser() {
    }

    public static Optional<ParsedStatEvent> parse(String rawText) {
        if (rawText == null || rawText.isEmpty()) {
            return Optional.empty();
        }
        String plain = TextSanitizer.stripToPlain(rawText);
        if (plain.isEmpty()) {
            return Optional.empty();
        }

        // Ignore header-style energy drain notifications like "-2 Energy"
        if (NEGATIVE_ENERGY_COST_PATTERN.matcher(plain).find()) {
            String withoutEnergyCost = NEGATIVE_ENERGY_COST_PATTERN.matcher(plain).replaceAll("").trim();
            if (withoutEnergyCost.isEmpty()) {
                return Optional.empty();
            }
            plain = withoutEnergyCost;
        }

        Matcher exact = EXACT_CAPPED_PATTERN.matcher(plain);
        if (exact.find()) {
            Optional<MountStat> stat = MountStat.fromName(exact.group("stat"));
            if (stat.isPresent()) {
                int cur = Integer.parseInt(exact.group("cur"));
                int cap = Integer.parseInt(exact.group("cap"));
                if (cap > 0 && cur <= cap + 5) {
                    return Optional.of(new ParsedStatEvent(UpdateKind.EXACT_CAPPED, stat.get(), cur, cap));
                }
            }
        }

        Matcher setLvl = SET_LEVEL_PATTERN.matcher(plain);
        if (setLvl.find()) {
            Optional<MountStat> stat = MountStat.fromName(setLvl.group("stat"));
            if (stat.isPresent()) {
                int lvl = Integer.parseInt(setLvl.group("lvl"));
                if (lvl >= 0 && lvl <= 500) {
                    return Optional.of(new ParsedStatEvent(UpdateKind.SET_LEVEL, stat.get(), lvl, -1));
                }
            }
        }

        Matcher prefixDelta = PREFIX_DELTA_PATTERN.matcher(plain);
        if (prefixDelta.find()) {
            Optional<MountStat> stat = MountStat.fromName(prefixDelta.group("stat"));
            if (stat.isPresent()) {
                int delta = Integer.parseInt(prefixDelta.group("delta"));
                if (delta > 0 && delta <= 20) {
                    return Optional.of(new ParsedStatEvent(UpdateKind.DELTA, stat.get(), delta, -1));
                }
            }
        }

        Matcher suffixDelta = SUFFIX_DELTA_PATTERN.matcher(plain);
        if (suffixDelta.find()) {
            Optional<MountStat> stat = MountStat.fromName(suffixDelta.group("stat"));
            if (stat.isPresent()) {
                String deltaStr = suffixDelta.group("delta1");
                if (deltaStr == null) {
                    deltaStr = suffixDelta.group("delta2");
                }
                if (deltaStr == null) {
                    deltaStr = suffixDelta.group("delta3");
                }
                if (deltaStr != null) {
                    int delta = Integer.parseInt(deltaStr);
                    if (delta > 0 && delta <= 20) {
                        return Optional.of(new ParsedStatEvent(UpdateKind.DELTA, stat.get(), delta, -1));
                    }
                }
            }
        }

        Matcher mention = STAT_MENTION_PATTERN.matcher(plain);
        if (mention.find()) {
            Optional<MountStat> stat = MountStat.fromName(mention.group("stat"));
            if (stat.isPresent()) {
                return Optional.of(new ParsedStatEvent(UpdateKind.PICKUP_MENTION, stat.get(), 0, -1));
            }
        }

        return Optional.empty();
    }

    public static Optional<MountStat> detectStatFromModelOrName(String text) {
        if (text == null || text.isEmpty()) {
            return Optional.empty();
        }
        String lower = TextSanitizer.stripToPlain(text).toLowerCase();
        if (lower.contains("jump_height") || lower.contains("jump height") || lower.contains("jump")) {
            return Optional.of(MountStat.JUMP_HEIGHT);
        }
        if (lower.contains("altitude")) {
            return Optional.of(MountStat.ALTITUDE);
        }
        if (lower.contains("acceleration") || lower.contains("accel")) {
            return Optional.of(MountStat.ACCELERATION);
        }
        if (lower.contains("handling")) {
            return Optional.of(MountStat.HANDLING);
        }
        if (lower.contains("toughness")) {
            return Optional.of(MountStat.TOUGHNESS);
        }
        if (lower.contains("training")) {
            return Optional.of(MountStat.TRAINING);
        }
        if (lower.contains("boost") && !lower.contains("speed_boost") && !lower.contains("speed boost")) {
            return Optional.of(MountStat.BOOST);
        }
        if (lower.contains("energy") && !lower.contains("battery") && !lower.contains("restore")) {
            return Optional.of(MountStat.ENERGY);
        }
        if (lower.contains("speed") && !lower.contains("boot")) {
            return Optional.of(MountStat.SPEED);
        }
        return Optional.empty();
    }
}
