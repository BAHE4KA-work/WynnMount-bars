package com.wynnmountbars.parser;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wynnmountbars.model.MountData;
import com.wynnmountbars.model.MountStat;
import com.wynnmountbars.model.MountType;
import com.wynnmountbars.model.StatProgress;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MountLoreParserTest {

    @Test
    void parsesExactWynncraftHorseWhistleWithAllStatsFilled() {
        String rawName = "\uDAFC\uDC00Horse Whistle\uDAFC\uDC00";
        List<String> rawLore = List.of(
                "§f\uDB00\uDC01§#ede0d4ff240§f Potential",
                "§f\uE00E\uDB00\uDC01§7 Gray-Argent",
                "§8\uE023\uDAFF\uDFF7§#ede0d4ff\uF010§7\uDB00\uDC05Energy 102/227",
                "§a✔ §7Combat Level 9",
                "§a✔ §7Quest Stable Story",
                "§fSpeed\uDB00\uDC30§#acfac6ff10§7/10§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fAcceleration\uDB00\uDC20§#acfac6ff10§7/10§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fJump Height\uDB00\uDC20§#acfac6ff12§7/12§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fEnergy\uDB00\uDC30§#acfac6ff10§7/10§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fHandling\uDB00\uDC30§#acfac6ff18§7/18§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fToughness\uDB00\uDC30§#acfac6ff10§7/10§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fBoost\uDB00\uDC30§#acfac6ff10§7/10§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fTraining\uDB00\uDC30§#acfac6ff15§7/15§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§7Right-Click to Summon",
                "§7Drop to Destroy"
        );

        Optional<MountData> opt = MountLoreParser.parse(rawName, rawLore);
        assertTrue(opt.isPresent());

        MountData data = opt.get();
        assertEquals("Horse", data.mountName());
        assertEquals(MountType.HORSE, data.mountType());
        assertTrue(data.summonItem());
        assertEquals(240, data.potential());
        assertEquals(102, data.currentEnergy());
        assertEquals(227, data.maxEnergy());
        assertEquals(8, data.stats().size());
        assertFalse(data.hasUnfilledStats(), "Header Energy 102/227 must NOT be treated as an unfilled Energy stat");
        assertTrue(data.unfilledStats().isEmpty());
    }

    @Test
    void filtersOutFilledStatsAndKeepsOnlyUnfilledStatsInOrder() {
        String rawName = "\uDAFC\uDC00Storm's Flute\uDAFC\uDC00";
        List<String> rawLore = List.of(
                "§f\uDB00\uDC01§#ede0d4ff1.2k§f Potential",
                "§8\uE023\uDAFF\uDFF7§#ede0d4ff\uF008§7\uDB00\uDC05Energy 80/300",
                "§fSpeed\uDB00\uDC30§#acfac6ff7§7/15 §8(25)§f §8\uE023\uDAFF\uDFF7§a\uF010§7\uDAFF\uDFF7\uF014",
                "§fAcceleration\uDB00\uDC20§#acfac6ff12§7/12 §8(20)§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fAltitude\uDB00\uDC20§#acfac6ff4§7/10 §8(18)§f §8\uE023\uDAFF\uDFF7§a\uF00C§7\uDAFF\uDFF7\uF015",
                "§fEnergy\uDB00\uDC30§#acfac6ff9§7/12§f §8\uE023\uDAFF\uDFF7§a\uF018§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fHandling\uDB00\uDC30§#acfac6ff14§7/14§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fToughness\uDB00\uDC30§#acfac6ff10§7/10§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fBoost\uDB00\uDC30§#acfac6ff0§7/10§f §8\uE023\uDAFF\uDFF7§a\uF000§7\uDAFF\uDFF7\uDB00\uDC09",
                "§fTraining\uDB00\uDC30§#acfac6ff15§7/15§f §8\uE023\uDAFF\uDFF7§a\uF024§7\uDAFF\uDFF7\uDB00\uDC09",
                "§7Right-Click to Summon"
        );

        Optional<MountData> opt = MountLoreParser.parse(rawName, rawLore);
        assertTrue(opt.isPresent());

        MountData data = opt.get();
        assertEquals("Storm", data.mountName());
        assertEquals(MountType.WYVERN, data.mountType());
        assertTrue(data.summonItem());
        assertEquals(1200, data.potential());
        assertEquals(80, data.currentEnergy());
        assertEquals(300, data.maxEnergy());

        List<StatProgress> unfilled = data.unfilledStats();
        assertEquals(4, unfilled.size());
        assertEquals(MountStat.SPEED, unfilled.get(0).stat());
        assertEquals(7, unfilled.get(0).current());
        assertEquals(15, unfilled.get(0).cap());
        assertEquals(25, unfilled.get(0).max());

        assertEquals(MountStat.ALTITUDE, unfilled.get(1).stat());
        assertEquals(4, unfilled.get(1).current());
        assertEquals(10, unfilled.get(1).cap());

        assertEquals(MountStat.ENERGY, unfilled.get(2).stat());
        assertEquals(9, unfilled.get(2).current());
        assertEquals(12, unfilled.get(2).cap());

        assertEquals(MountStat.BOOST, unfilled.get(3).stat());
        assertEquals(0, unfilled.get(3).current());
        assertEquals(10, unfilled.get(3).cap());
    }

    @Test
    void distinguishesSaddleNonSummonItemFromWhistle() {
        Optional<MountData> saddle = MountLoreParser.parse(
                "\uDAFC\uDC00Horse Saddle\uDAFC\uDC00",
                List.of("§fSpeed 5/10", "§fBoost 2/10"));
        assertTrue(saddle.isPresent());
        assertFalse(saddle.get().summonItem());

        Optional<MountData> ocarina = MountLoreParser.parse(
                "\uDAFC\uDC00Adasaur Ocarina\uDAFC\uDC00",
                List.of("§fSpeed 5/10", "§fBoost 2/10", "Right-Click to Summon"));
        assertTrue(ocarina.isPresent());
        assertTrue(ocarina.get().summonItem());
        assertEquals(MountType.ADASAUR, ocarina.get().mountType());
    }
}
