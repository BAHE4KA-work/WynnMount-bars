package com.wynnmountbars.feeding;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.wynnmountbars.feeding.MountFeederRowAnalyzer.RowFeedingStatus;
import com.wynnmountbars.feeding.MountFeederRowAnalyzer.StatChange;
import com.wynnmountbars.model.MountData;
import com.wynnmountbars.model.MountStat;
import com.wynnmountbars.model.MountType;
import com.wynnmountbars.model.StatProgress;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class MountFeederRowAnalyzerTest {

    @Test
    void parsesFeedingAndBreedingTimersFromRawLore() {
        assertEquals(272L, MountFeederRowAnalyzer.parseFeedingTimerSeconds(
                List.of("§7Feeding in 4m 32s")));
        assertEquals(3665L, MountFeederRowAnalyzer.parseFeedingTimerSeconds(
                List.of("§7\uDB00\uDC01Feeding in 1h 1m 5s")));
        assertEquals(90000L, MountFeederRowAnalyzer.parseBreedingTimerSeconds(
                List.of("§dBreeding in 1d 1h")));
    }

    @Test
    void computesExactRemainingTimeAndCappedStatChangesForQueuedFood() {
        MountData horse = new MountData(
                "Horse",
                MountType.HORSE,
                false,
                550,
                100,
                200,
                List.of(
                        new StatProgress(MountStat.SPEED, 10, 10, 30),
                        new StatProgress(MountStat.ACCELERATION, 10, 10, 25),
                        new StatProgress(MountStat.JUMP_HEIGHT, 10, 10, 20),
                        new StatProgress(MountStat.ENERGY, 10, 10, 20),
                        new StatProgress(MountStat.HANDLING, 10, 10, 18),
                        new StatProgress(MountStat.TOUGHNESS, 10, 10, 20),
                        new StatProgress(MountStat.BOOST, 10, 10, 20),
                        new StatProgress(MountStat.TRAINING, 10, 10, 14)));

        // Queue 2x Trout Oil (Tier 10): each adds Jump +2, Handling +8, Training +5
        FeedingMaterial troutOil = FeedingMaterial.identifyByName("Trout Oil [★★★]").orElseThrow();
        Optional<RowFeedingStatus> statusOpt = MountFeederRowAnalyzer.analyzeRow(
                1, 18, horse, List.of(troutOil, troutOil), 2, 40L, null);

        assertTrue(statusOpt.isPresent());
        RowFeedingStatus status = statusOpt.get();
        assertFalse(status.breeding());

        // 1st item uses live 40s timer; after 1st item limits sum = 10*5 + 12 + 18 + 14 = 94, avg ceil(94/8)=12 -> 5m (300s)
        assertEquals(40L + 300L, status.totalRemainingSeconds());
        assertEquals("5m 40s", MountFeederRowAnalyzer.formatRemainingCompact(status.totalRemainingSeconds()));

        List<StatChange> changes = status.statChanges();
        assertEquals(3, changes.size());

        // Jump Height: 10 -> 14 (+4, not maxed)
        assertEquals(MountStat.JUMP_HEIGHT, changes.get(0).stat());
        assertEquals(10, changes.get(0).beforeLimit());
        assertEquals(14, changes.get(0).afterLimit());
        assertEquals(4, changes.get(0).delta());
        assertFalse(changes.get(0).reachedMax());

        // Handling: 10 + 8 + 8 = 26 capped at max 18 -> 10 -> 18 (+8, reachedMax=true)
        assertEquals(MountStat.HANDLING, changes.get(1).stat());
        assertEquals(10, changes.get(1).beforeLimit());
        assertEquals(18, changes.get(1).afterLimit());
        assertEquals(8, changes.get(1).delta());
        assertTrue(changes.get(1).reachedMax());

        // Training: 10 + 5 + 5 = 20 capped at max 14 -> 10 -> 14 (+4, reachedMax=true)
        assertEquals(MountStat.TRAINING, changes.get(2).stat());
        assertEquals(10, changes.get(2).beforeLimit());
        assertEquals(14, changes.get(2).afterLimit());
        assertEquals(4, changes.get(2).delta());
        assertTrue(changes.get(2).reachedMax());
    }

    @Test
    void returnsEmptyWhenMountIsNotFeeding() {
        MountData horse = new MountData(
                "Horse",
                MountType.HORSE,
                false,
                240,
                100,
                200,
                List.of(new StatProgress(MountStat.SPEED, 10, 10, 20)));

        assertTrue(MountFeederRowAnalyzer.analyzeRow(0, 9, horse, List.of(), 0, null, null).isEmpty());
    }
}
