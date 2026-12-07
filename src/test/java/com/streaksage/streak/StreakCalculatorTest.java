package com.streaksage.streak;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;

class StreakCalculatorTest {

    private static final LocalDate D1 = LocalDate.of(2026, 12, 1);

    @Test
    void firstCompletionStartsStreakOfOne() {
        StreakState s = StreakCalculator.applyCompletion(StreakState.EMPTY, D1);
        assertThat(s).isEqualTo(new StreakState(1, 1, D1, D1));
    }

    @Test
    void consecutiveDayExtendsStreak() {
        StreakState s = StreakCalculator.applyCompletion(new StreakState(3, 3, D1, D1.plusDays(2)), D1.plusDays(3));
        assertThat(s.getCurrentStreak()).isEqualTo(4);
        assertThat(s.getLongestStreak()).isEqualTo(4);
        assertThat(s.getStreakStartDate()).isEqualTo(D1);
    }

    @Test
    void gapResetsCurrentButKeepsLongest() {
        StreakState s = StreakCalculator.applyCompletion(new StreakState(5, 5, D1, D1.plusDays(4)), D1.plusDays(7));
        assertThat(s).isEqualTo(new StreakState(1, 5, D1.plusDays(7), D1.plusDays(7)));
    }

    @Test
    void sameDayIsIdempotent() {
        StreakState before = new StreakState(2, 4, D1, D1.plusDays(1));
        assertThat(StreakCalculator.applyCompletion(before, D1.plusDays(1))).isSameAs(before);
    }

    @Test
    void backfillRequiresFullRecompute() {
        assertThat(StreakCalculator.applyCompletion(new StreakState(1, 1, D1.plusDays(5), D1.plusDays(5)), D1))
                .isNull();
    }

    @Test
    void fromHistoryFindsLongestAndCurrentRun() {
        // run of 3 (1..3), gap, run of 2 (6..7)
        StreakState s = StreakCalculator.fromHistory(Arrays.asList(
                D1, D1.plusDays(1), D1.plusDays(2), D1.plusDays(5), D1.plusDays(6)));
        assertThat(s).isEqualTo(new StreakState(2, 3, D1.plusDays(5), D1.plusDays(6)));
    }

    @Test
    void backfillThatBridgesAGapJoinsRuns() {
        StreakState s = StreakCalculator.fromHistory(Arrays.asList(
                D1, D1.plusDays(1), D1.plusDays(2), D1.plusDays(3), D1.plusDays(4)));
        assertThat(s).isEqualTo(new StreakState(5, 5, D1, D1.plusDays(4)));
    }

    @Test
    void emptyHistory() {
        assertThat(StreakCalculator.fromHistory(Collections.<LocalDate>emptyList())).isEqualTo(StreakState.EMPTY);
    }

    @Test
    void effectiveStreakAliveTodayAndYesterdayButNotAfter() {
        LocalDate today = D1.plusDays(10);
        assertThat(StreakCalculator.effectiveCurrentStreak(4, today, today)).isEqualTo(4);
        assertThat(StreakCalculator.effectiveCurrentStreak(4, today.minusDays(1), today)).isEqualTo(4);
        assertThat(StreakCalculator.effectiveCurrentStreak(4, today.minusDays(2), today)).isZero();
        assertThat(StreakCalculator.effectiveCurrentStreak(0, null, today)).isZero();
    }
}
