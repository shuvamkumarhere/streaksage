package com.streaksage.kafka.event;

public enum HabitEventType {
    HABIT_CREATED,
    HABIT_UPDATED,
    HABIT_ARCHIVED,
    HABIT_COMPLETED,
    COMPLETION_UNDONE,
    /** Emitted by the streak consumer after it has committed a new streak value. */
    STREAK_UPDATED
}
