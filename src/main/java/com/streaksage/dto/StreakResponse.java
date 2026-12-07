package com.streaksage.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StreakResponse {

    private Long habitId;
    /** 0 if the user missed yesterday (streak broken), otherwise the stored run length. */
    private int currentStreak;
    private int longestStreak;
    private LocalDate streakStartDate;
    private LocalDate lastCompletedDate;
    private boolean completedToday;
    /** True when completed yesterday but not yet today – complete today to keep it alive. */
    private boolean atRisk;
}
