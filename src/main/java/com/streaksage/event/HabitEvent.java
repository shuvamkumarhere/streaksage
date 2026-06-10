package com.streaksage.event;

import java.io.Serializable;
import java.time.LocalDate;

public class HabitEvent implements Serializable {

    private Long habitId;
    private String eventType;      // COMPLETED, SKIPPED, CREATED, DELETED
    private LocalDate eventDate;
    private String notes;          // optional notes

    // Constructors
    public HabitEvent() {}

    public HabitEvent(Long habitId, String eventType, LocalDate eventDate) {
        this.habitId = habitId;
        this.eventType = eventType;
        this.eventDate = eventDate;
    }

    public HabitEvent(Long habitId, String eventType, LocalDate eventDate, String notes) {
        this.habitId = habitId;
        this.eventType = eventType;
        this.eventDate = eventDate;
        this.notes = notes;
    }

    // Getters
    public Long getHabitId() { return habitId; }
    public String getEventType() { return eventType; }
    public LocalDate getEventDate() { return eventDate; }
    public String getNotes() { return notes; }

    // Setters
    public void setHabitId(Long habitId) { this.habitId = habitId; }
    public void setEventType(String eventType) { this.eventType = eventType; }
    public void setEventDate(LocalDate eventDate) { this.eventDate = eventDate; }
    public void setNotes(String notes) { this.notes = notes; }

    @Override
    public String toString() {
        return "HabitEvent{" +
                "habitId=" + habitId +
                ", eventType='" + eventType + '\'' +
                ", eventDate=" + eventDate +
                ", notes='" + notes + '\'' +
                '}';
    }
}