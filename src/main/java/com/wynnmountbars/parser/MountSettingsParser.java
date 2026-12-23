package com.wynnmountbars.parser;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/**
 * Reads Wynncraft's "Mount Settings" container menu to detect the live state
 * of the "Mount Training" toggle (Enabled vs Disabled).
 */
public final class MountSettingsParser {
    public record StyledSpan(String text, Integer rgb) {
    }

    private MountSettingsParser() {
    }

    public static Optional<Boolean> detectTrainingToggle(AbstractContainerMenu menu) {
        if (menu == null) {
            return Optional.empty();
        }
        for (Slot slot : menu.slots) {
            ItemStack stack = slot.getItem();
            if (stack == null || stack.isEmpty()) {
                continue;
            }
            Optional<Boolean> result = parseToggleItem(stack);
            if (result.isPresent()) {
                return result;
            }
        }
        return Optional.empty();
    }

    public static Optional<Boolean> parseToggleItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }

        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        String rawName = customName != null ? customName.getString() : stack.getHoverName().getString();
        String plainName = TextSanitizer.stripToPlain(rawName);
        if (!isMountTrainingTitle(plainName)) {
            return Optional.empty();
        }

        ItemLore itemLore = stack.get(DataComponents.LORE);
        if (itemLore == null || itemLore.lines().isEmpty()) {
            return Optional.empty();
        }

        List<List<StyledSpan>> styledLines = new ArrayList<>(itemLore.lines().size());
        for (Component line : itemLore.lines()) {
            styledLines.add(extractSpans(line));
        }

        return parseToggleFromStyledLines(plainName, styledLines);
    }

    public static Optional<Boolean> parseToggleFromStyledLines(String plainName, List<List<StyledSpan>> loreLines) {
        if (!isMountTrainingTitle(plainName) || loreLines == null || loreLines.isEmpty()) {
            return Optional.empty();
        }

        Integer enabledColor = null;
        Integer disabledColor = null;

        for (List<StyledSpan> spans : loreLines) {
            StringBuilder fullRaw = new StringBuilder();
            for (StyledSpan span : spans) {
                fullRaw.append(span.text());
            }
            String plainLine = TextSanitizer.stripToPlain(fullRaw.toString());
            if (plainLine.isEmpty()) {
                continue;
            }

            boolean hasEnabled = matchesOption(plainLine, "Enabled");
            boolean hasDisabled = matchesOption(plainLine, "Disabled");

            if (hasEnabled && !hasDisabled) {
                enabledColor = findColorForKeyword(spans, "Enabled");
            } else if (hasDisabled && !hasEnabled) {
                disabledColor = findColorForKeyword(spans, "Disabled");
            }
        }

        if (enabledColor == null || disabledColor == null) {
            return Optional.empty();
        }

        return decideEnabled(enabledColor, disabledColor);
    }

    public static Optional<Boolean> decideEnabled(int enabledRgb, int disabledRgb) {
        boolean enabledGreen = isGreenish(enabledRgb);
        boolean disabledGreen = isGreenish(disabledRgb);
        if (enabledGreen && !disabledGreen) {
            return Optional.of(true);
        }
        if (disabledGreen && !enabledGreen) {
            return Optional.of(false);
        }

        boolean disabledRed = isReddish(disabledRgb);
        boolean enabledRed = isReddish(enabledRgb);
        if (disabledRed && !enabledRed) {
            return Optional.of(false);
        }

        boolean enabledGray = isDimGray(enabledRgb);
        boolean disabledGray = isDimGray(disabledRgb);
        if (!enabledGray && disabledGray) {
            return Optional.of(true);
        }
        if (enabledGray && !disabledGray) {
            return Optional.of(false);
        }

        int enabledScore = visualProminence(enabledRgb);
        int disabledScore = visualProminence(disabledRgb);
        if (enabledScore > disabledScore + 25) {
            return Optional.of(true);
        }
        if (disabledScore > enabledScore + 25) {
            return Optional.of(false);
        }

        return Optional.empty();
    }

    private static boolean isMountTrainingTitle(String plainName) {
        if (plainName == null || plainName.isEmpty()) {
            return false;
        }
        String lower = plainName.toLowerCase();
        return lower.equals("mount training") || lower.contains("mount training");
    }

    private static boolean matchesOption(String plainLine, String keyword) {
        String trimmed = plainLine.trim();
        if (trimmed.equalsIgnoreCase(keyword)) {
            return true;
        }
        if (trimmed.length() <= keyword.length() + 4 && trimmed.toLowerCase().endsWith(keyword.toLowerCase())) {
            String prefix = trimmed.substring(0, trimmed.length() - keyword.length()).trim();
            return prefix.isEmpty()
                    || prefix.equals("-")
                    || prefix.equals("–")
                    || prefix.equals("—")
                    || prefix.equals("•")
                    || prefix.equals("*")
                    || prefix.equals(">")
                    || prefix.equals("✔")
                    || prefix.equals("✘");
        }
        return false;
    }

    private static List<StyledSpan> extractSpans(Component component) {
        List<StyledSpan> spans = new ArrayList<>();
        component.visitUnbounded((style, text) -> {
            if (text != null && !text.isEmpty()) {
                Integer styleRgb = styleToRgb(style);
                appendWithLegacyCodes(spans, text, styleRgb);
            }
            return Optional.empty();
        }, Style.EMPTY);
        return spans;
    }

    private static void appendWithLegacyCodes(List<StyledSpan> out, String text, Integer inheritedRgb) {
        if (text.indexOf('§') < 0) {
            out.add(new StyledSpan(text, inheritedRgb));
            return;
        }

        Integer currentRgb = inheritedRgb;
        StringBuilder buf = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                if (!buf.isEmpty()) {
                    out.add(new StyledSpan(buf.toString(), currentRgb));
                    buf.setLength(0);
                }
                char code = text.charAt(i + 1);
                if (code == '#' && i + 8 <= text.length()) {
                    String hex = text.substring(i + 2, i + 8);
                    try {
                        currentRgb = Integer.parseInt(hex, 16) & 0xFFFFFF;
                    } catch (NumberFormatException ignored) {
                        // ignore malformed hex
                    }
                    i += (i + 10 <= text.length() && isHex(text.charAt(i + 8)) && isHex(text.charAt(i + 9))) ? 10 : 8;
                    continue;
                }
                ChatFormatting fmt = ChatFormatting.getByCode(code);
                if (fmt != null) {
                    if (fmt == ChatFormatting.RESET) {
                        currentRgb = 0xFFFFFF;
                    } else {
                        TextColor tc = TextColor.fromLegacyFormat(fmt);
                        if (tc != null) {
                            currentRgb = tc.getValue() & 0xFFFFFF;
                        }
                    }
                }
                i += 2;
                continue;
            }
            buf.append(c);
            i++;
        }
        if (!buf.isEmpty()) {
            out.add(new StyledSpan(buf.toString(), currentRgb));
        }
    }

    private static boolean isHex(char c) {
        return (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
    }

    private static Integer styleToRgb(Style style) {
        if (style == null) {
            return null;
        }
        TextColor color = style.getColor();
        return color != null ? (color.getValue() & 0xFFFFFF) : null;
    }

    private static Integer findColorForKeyword(List<StyledSpan> spans, String keyword) {
        String lowerKeyword = keyword.toLowerCase();
        Integer fallback = null;
        for (StyledSpan span : spans) {
            String plain = TextSanitizer.stripToPlain(span.text());
            if (plain.isEmpty()) {
                continue;
            }
            int rgb = span.rgb() != null ? span.rgb() : 0xFFFFFF;
            if (plain.toLowerCase().contains(lowerKeyword)) {
                return rgb;
            }
            fallback = rgb;
        }
        return fallback;
    }

    private static boolean isGreenish(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return g >= 130 && (g - r) >= 40 && (g - b) >= 30;
    }

    private static boolean isReddish(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return r >= 130 && (r - g) >= 40 && (r - b) >= 30;
    }

    private static boolean isDimGray(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        int avg = (r + g + b) / 3;
        return (max - min) <= 28 && avg <= 180;
    }

    private static int visualProminence(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        int chroma = max - min;
        int lum = (r * 30 + g * 59 + b * 11) / 100;
        return lum + chroma * 2;
    }
}
