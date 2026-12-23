package com.wynnmountbars.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wynnmountbars.parser.MountSettingsParser.StyledSpan;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MountSettingsParserTest {

    @Test
    void detectsEnabledWhenEnabledIsGreenAndDisabledIsDarkGray() {
        List<List<StyledSpan>> lore = List.of(
                List.of(new StyledSpan("Defines if training powerups and", 0xAAAAAA)),
                List.of(new StyledSpan("boosts should spawn while riding", 0xAAAAAA)),
                List.of(new StyledSpan("", 0xFFFFFF)),
                List.of(new StyledSpan("- ", 0x55FF55), new StyledSpan("Enabled", 0x55FF55)),
                List.of(new StyledSpan("- ", 0x555555), new StyledSpan("Disabled", 0x555555)),
                List.of(new StyledSpan("Click to Toggle", 0xAAAAAA))
        );

        Optional<Boolean> result = MountSettingsParser.parseToggleFromStyledLines("Mount Training", lore);
        assertEquals(Optional.of(true), result);
    }

    @Test
    void detectsDisabledWhenDisabledIsRedAndEnabledIsDarkGray() {
        List<List<StyledSpan>> lore = List.of(
                List.of(new StyledSpan("- Enabled", 0x555555)),
                List.of(new StyledSpan("- Disabled", 0xFF5555))
        );

        Optional<Boolean> result = MountSettingsParser.parseToggleFromStyledLines("Mount Training", lore);
        assertEquals(Optional.of(false), result);
    }

    @Test
    void detectsDisabledWhenDisabledIsGreenAndEnabledIsGray() {
        List<List<StyledSpan>> lore = List.of(
                List.of(new StyledSpan("- Enabled", 0xAAAAAA)),
                List.of(new StyledSpan("- Disabled", 0x55FF55))
        );

        Optional<Boolean> result = MountSettingsParser.parseToggleFromStyledLines("Mount Training", lore);
        assertEquals(Optional.of(false), result);
    }

    @Test
    void ignoresUnrelatedSettingsItems() {
        List<List<StyledSpan>> lore = List.of(
                List.of(new StyledSpan("- Enabled", 0x55FF55)),
                List.of(new StyledSpan("- Disabled", 0x555555))
        );

        Optional<Boolean> result = MountSettingsParser.parseToggleFromStyledLines("Mount Camera", lore);
        assertTrue(result.isEmpty());
    }
}
