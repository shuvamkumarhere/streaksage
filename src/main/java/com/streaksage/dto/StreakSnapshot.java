package com.streaksage.dto;

import com.streaksage.entity.Streak;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

/**
 * What lives in the Redis {@code streaks} cache: the stored aggregate exactly as the
 * consumer computed it, plus the user's timezone so the API can decide whether the
 * streak is still alive "today" without another DB round-trip.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StreakSnapshot {

    private Long habitId;
    private Long userId;
    private String timezone;
    private int currentStreak;
    private int longestStreak;
    private LocalDate streakStartDate;
    private LocalDate lastCompletedDate;
    private Instant computedAt;

    public static StreakSnapshot from(Streak s, String timezone) {
        return StreakSnapshot.builder()
                .habitId(s.getHabitId())
                .userId(s.getUserId())
                .timezone(timezone)
                .currentStreak(s.getCurrentStreak())
                .longestStreak(s.getLongestStreak())
                .streakStartDate(s.getStreakStartDate())
                .lastCompletedDate(s.getLastCompletedDate())
                .computedAt(Instant.now())
                .build();
    }

    public static StreakSnapshot empty(Long habitId, Long userId, String timezone) {
        return StreakSnapshot.builder()
                .habitId(habitId).userId(userId).timezone(timezone)
                .computedAt(Instant.now())
                .build();
    }
}
