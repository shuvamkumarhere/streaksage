package com.streaksage.dto;

import com.streaksage.entity.UserStats;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserStatsResponse {

    private Long userId;
    private int totalHabits;
    private int activeHabits;
    private long totalCompletions;
    private int completionsLast7d;
    private int completionsLast30d;
    private BigDecimal completionRate30d;
    private int bestStreak;
    private int activeStreaks;
    private Instant computedAt;

    public static UserStatsResponse from(UserStats s) {
        return UserStatsResponse.builder()
                .userId(s.getUserId())
                .totalHabits(s.getTotalHabits())
                .activeHabits(s.getActiveHabits())
                .totalCompletions(s.getTotalCompletions())
                .completionsLast7d(s.getCompletionsLast7d())
                .completionsLast30d(s.getCompletionsLast30d())
                .completionRate30d(s.getCompletionRate30d())
                .bestStreak(s.getBestStreak())
                .activeStreaks(s.getActiveStreaks())
                .computedAt(s.getUpdatedAt() != null ? s.getUpdatedAt() : Instant.now())
                .build();
    }
}
