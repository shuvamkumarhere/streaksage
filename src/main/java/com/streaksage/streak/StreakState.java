package com.streaksage.streak;

import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

import java.time.LocalDate;

/** Immutable value: the result of a streak computation. */
@Getter
@AllArgsConstructor
@EqualsAndHashCode
@ToString
public final class StreakState {

    public static final StreakState EMPTY = new StreakState(0, 0, null, null);

    /** Length of the consecutive-day run ending at {@link #lastCompletedDate}. */
    private final int currentStreak;
    private final int longestStreak;
    private final LocalDate streakStartDate;
    private final LocalDate lastCompletedDate;
}
