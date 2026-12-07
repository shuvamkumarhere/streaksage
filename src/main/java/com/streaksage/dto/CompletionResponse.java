package com.streaksage.dto;

import com.streaksage.entity.HabitCompletion;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompletionResponse {

    private Long id;
    private Long habitId;
    private LocalDate completionDate;
    private Instant completedAt;
    private String note;

    public static CompletionResponse from(HabitCompletion c) {
        return new CompletionResponse(c.getId(), c.getHabitId(), c.getCompletionDate(),
                c.getCompletedAt(), c.getNote());
    }
}
