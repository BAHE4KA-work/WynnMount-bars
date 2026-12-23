package com.wynnmountbars.parser;

import java.util.regex.Pattern;

public final class TextSanitizer {
    private static final Pattern FORMATTING_PATTERN = Pattern.compile("§(?:#[0-9a-fA-F]{6,8}|.)");

    private TextSanitizer() {
    }

    /**
     * Strips Minecraft formatting codes (§x, §#rrggbbaa), Private Use Area glyphs
     * (BMP PUA + Supplementary PUA-A/B used heavily by Wynncraft for spacing and icons),
     * and normalizes whitespace.
     */
    public static String stripToPlain(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }

        String noFmt = FORMATTING_PATTERN.matcher(raw).replaceAll("");
        StringBuilder out = new StringBuilder(noFmt.length());
        boolean lastWasSpace = true;

        int i = 0;
        while (i < noFmt.length()) {
            int cp = noFmt.codePointAt(i);
            i += Character.charCount(cp);

            if (isPrivateUseOrControl(cp) || Character.isWhitespace(cp)) {
                if (!lastWasSpace) {
                    out.append(' ');
                    lastWasSpace = true;
                }
            } else {
                out.appendCodePoint(cp);
                lastWasSpace = false;
            }
        }

        int len = out.length();
        if (len > 0 && out.charAt(len - 1) == ' ') {
            out.setLength(len - 1);
        }
        return out.toString();
    }

    public static boolean isPrivateUseOrControl(int codePoint) {
        if (codePoint >= 0xE000 && codePoint <= 0xF8FF) {
            return true;
        }
        if (codePoint >= 0xF0000 && codePoint <= 0x10FFFF) {
            return true;
        }
        int type = Character.getType(codePoint);
        return type == Character.PRIVATE_USE
                || type == Character.UNASSIGNED
                || type == Character.SURROGATE
                || type == Character.FORMAT
                || type == Character.CONTROL
                || Character.isISOControl(codePoint);
    }

    /**
     * Checks whether a PUA meter/icon glyph (such as U+E023 in Wynncraft tooltips)
     * appears before the given token in the raw unstripped string.
     */
    public static boolean hasMeterGlyphBefore(String raw, String token) {
        if (raw == null || token == null) {
            return false;
        }
        int tokenIdx = raw.indexOf(token);
        if (tokenIdx <= 0) {
            return false;
        }
        for (int i = 0; i < tokenIdx; ) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            if (cp >= 0xE000 && cp <= 0xF8FF) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks whether a PUA meter/icon glyph appears after the given index in the raw string.
     */
    public static boolean hasMeterGlyphAfter(String raw, String token) {
        if (raw == null || token == null) {
            return false;
        }
        int tokenIdx = raw.indexOf(token);
        if (tokenIdx < 0) {
            return false;
        }
        for (int i = tokenIdx + token.length(); i < raw.length(); ) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            if (cp >= 0xE000 && cp <= 0xF8FF) {
                return true;
            }
        }
        return false;
    }
}
