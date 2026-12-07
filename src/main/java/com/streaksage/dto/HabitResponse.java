package com.streaksage.dto;

import com.streaksage.entity.Habit;
import com.streaksage.entity.HabitStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class HabitResponse {

    private Long id;
    private Long userId;
    private String name;
    private String description;
    private HabitStatus status;
    private Instant createdAt;
    private Instant archivedAt;

    public static HabitResponse from(Habit h) {
        return new HabitResponse(h.getId(), h.getUser().getId(), h.getName(), h.getDescription(),
                h.getStatus(), h.getCreatedAt(), h.getArchivedAt());
    }
}
