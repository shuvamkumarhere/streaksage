package com.streaksage.streak;

import java.time.LocalDate;
import java.util.List;

/**
 * Pure, side-effect-free streak math for daily habits.
 *
 * <p>Two paths:
 * <ul>
 *   <li><b>Incremental</b> ({@link #applyCompletion}) – O(1). Handles the overwhelmingly common case
 *       of "completed today / the day after the last completion".</li>
 *   <li><b>Full</b> ({@link #fromHistory}) – O(n) over the habit's completion dates. Used for
 *       back-filled (out-of-order) completions and for undo, where an O(1) update is not possible.</li>
 * </ul>
 *
 * <p>The stored {@code currentStreak} is the length of the run ending at the last completion.
 * Whether that run is still <i>alive</i> depends on "today", which is decided at read time by
 * {@link #effectiveCurrentStreak} – so a cached value never goes stale just because midnight passed.
 */
public final class StreakCalculator {

    private StreakCalculator() {
    }

    /**
     * Incrementally apply one new completion date.
     *
     * @return the new state, or {@code null} if the date is older than the last completion
     *         (back-fill) and a full recomputation from history is required.
     */
    public static StreakState applyCompletion(StreakState state, LocalDate date) {
        LocalDate last = state.getLastCompletedDate();
        if (last == null) {
            return new StreakState(1, Math.max(1, state.getLongestStreak()), date, date);
        }
        if (date.isEqual(last)) {
            return state; // duplicate delivery / same day – idempotent no-op
        }
        if (date.isBefore(last)) {
            return null;  // back-fill: may join two runs, needs full recompute
        }
        if (date.isEqual(last.plusDays(1))) {
            int current = state.getCurrentStreak() + 1;
            return new StreakState(current, Math.max(current, state.getLongestStreak()),
                    state.getStreakStartDate(), date);
        }
        // gap of >= 1 missed day: a new run starts
        return new StreakState(1, Math.max(1, state.getLongestStreak()), date, date);
    }

    /** Full recomputation from ascending, distinct completion dates. */
    public static StreakState fromHistory(List<LocalDate> sortedDates) {
        if (sortedDates == null || sortedDates.isEmpty()) {
            return StreakState.EMPTY;
        }
        int longest = 0;
        int run = 0;
        LocalDate runStart = null;
        LocalDate prev = null;
        for (LocalDate d : sortedDates) {
            if (prev != null && d.isEqual(prev)) {
                continue;
            }
            if (prev != null && d.isEqual(prev.plusDays(1))) {
                run++;
            } else {
                run = 1;
                runStart = d;
            }
            longest = Math.max(longest, run);
            prev = d;
        }
        return new StreakState(run, longest, runStart, prev);
    }

    /** The streak as the user sees it on {@code today}: alive only if completed today or yesterday. */
    public static int effectiveCurrentStreak(int storedCurrent, LocalDate lastCompleted, LocalDate today) {
        if (lastCompleted == null) {
            return 0;
        }
        return lastCompleted.isBefore(today.minusDays(1)) ? 0 : storedCurrent;
    }
}
