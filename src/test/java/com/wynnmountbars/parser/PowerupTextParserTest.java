package com.wynnmountbars.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wynnmountbars.model.MountStat;
import com.wynnmountbars.parser.PowerupTextParser.ParsedStatEvent;
import com.wynnmountbars.parser.PowerupTextParser.UpdateKind;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PowerupTextParserTest {

    @Test
    void parsesExactCappedStatPopup() {
        Optional<ParsedStatEvent> ev = PowerupTextParser.parse("§aSpeed §f8/15");
        assertTrue(ev.isPresent());
        assertEquals(UpdateKind.EXACT_CAPPED, ev.get().kind());
        assertEquals(MountStat.SPEED, ev.get().stat());
        assertEquals(8, ev.get().value());
        assertEquals(15, ev.get().cap());
    }

    @Test
    void parsesPrefixAndSuffixLevelDeltas() {
        Optional<ParsedStatEvent> prefix = PowerupTextParser.parse("§e+1 Jump Height");
        assertTrue(prefix.isPresent());
        assertEquals(UpdateKind.DELTA, prefix.get().kind());
        assertEquals(MountStat.JUMP_HEIGHT, prefix.get().stat());
        assertEquals(1, prefix.get().value());

        Optional<ParsedStatEvent> suffix = PowerupTextParser.parse("§bAcceleration +1");
        assertTrue(suffix.isPresent());
        assertEquals(UpdateKind.DELTA, suffix.get().kind());
        assertEquals(MountStat.ACCELERATION, suffix.get().stat());
        assertEquals(1, suffix.get().value());
    }

    @Test
    void doesNotTreatPercentageXpGainAsIntegerLevelDelta() {
        Optional<ParsedStatEvent> ev = PowerupTextParser.parse("§e+25% Speed");
        assertTrue(ev.isPresent());
        assertEquals(UpdateKind.PICKUP_MENTION, ev.get().kind());
        assertEquals(MountStat.SPEED, ev.get().stat());
    }

    @Test
    void ignoresEnergyDrainCostNotification() {
        assertTrue(PowerupTextParser.parse("§c-2 Energy").isEmpty());
        assertTrue(PowerupTextParser.parse("§c-3 Energy").isEmpty());

        // Energy drain combined with an actual stat gain should still parse the stat gain
        Optional<ParsedStatEvent> combined = PowerupTextParser.parse("§e+1 Speed §c-2 Energy");
        assertTrue(combined.isPresent());
        assertEquals(UpdateKind.DELTA, combined.get().kind());
        assertEquals(MountStat.SPEED, combined.get().stat());
    }

    @Test
    void detectsStatFromModelPathsWhileIgnoringTemporaryBuffs() {
        assertEquals(Optional.of(MountStat.SPEED), PowerupTextParser.detectStatFromModelOrName("mount/powerup_speed"));
        assertEquals(Optional.of(MountStat.JUMP_HEIGHT), PowerupTextParser.detectStatFromModelOrName("mount/jump_height_orb"));
        assertEquals(Optional.of(MountStat.HANDLING), PowerupTextParser.detectStatFromModelOrName("powerup/handling"));
        assertTrue(PowerupTextParser.detectStatFromModelOrName("mount/speed_boost_boot").isEmpty());
        assertTrue(PowerupTextParser.detectStatFromModelOrName("mount/energy_battery").isEmpty());
    }
}
