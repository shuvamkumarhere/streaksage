package com.streaksage.kafka.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Message published to the {@code habit-events} topic. Keyed by habitId so all
 * events of one habit land in the same partition and are processed in order.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HabitEvent {

    private String eventId;
    private HabitEventType type;
    private Long userId;
    private Long habitId;
    /** Only for HABIT_COMPLETED / COMPLETION_UNDONE. */
    private LocalDate completionDate;
    private Instant occurredAt;

    public static HabitEvent of(HabitEventType type, Long userId, Long habitId, LocalDate completionDate) {
        return HabitEvent.builder()
                .eventId(UUID.randomUUID().toString())
                .type(type)
                .userId(userId)
                .habitId(habitId)
                .completionDate(completionDate)
                .occurredAt(Instant.now())
                .build();
    }

    /**
     * Analytics reads the streaks table, so for completion events it must wait until the
     * streak consumer has committed – it reacts to STREAK_UPDATED instead of the raw event.
     */
    public boolean triggersStatsRecompute() {
        return !affectsStreak();
    }

    public boolean affectsStreak() {
        return type == HabitEventType.HABIT_COMPLETED || type == HabitEventType.COMPLETION_UNDONE;
    }
}
