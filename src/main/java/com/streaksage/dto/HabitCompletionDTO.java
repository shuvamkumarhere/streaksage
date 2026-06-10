package com.streaksage.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.streaksage.model.HabitCompletion;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class HabitCompletionDTO {

    private Long id;
    private Long habitId;          // ← just the id, not the whole Habit object!
    private String habitName;      // ← just the name for convenience

    @JsonSerialize(using = LocalDateSerializer.class)
    @JsonDeserialize(using = LocalDateDeserializer.class)
    private LocalDate completedDate;

    private HabitCompletion.Status status;
    private String notes;

    @JsonSerialize(using = LocalDateTimeSerializer.class)
    @JsonDeserialize(using = LocalDateTimeDeserializer.class)
    private LocalDateTime createdAt;

    // Constructor that converts HabitCompletion → DTO
    public static HabitCompletionDTO fromEntity(HabitCompletion completion) {
        HabitCompletionDTO dto = new HabitCompletionDTO();
        dto.setId(completion.getId());
        dto.setHabitId(completion.getHabit().getId());
        dto.setHabitName(completion.getHabit().getName());
        dto.setCompletedDate(completion.getCompletedDate());
        dto.setStatus(completion.getStatus());
        dto.setNotes(completion.getNotes());
        dto.setCreatedAt(completion.getCreatedAt());
        return dto;
    }

    // Getters
    public Long getId() { return id; }
    public Long getHabitId() { return habitId; }
    public String getHabitName() { return habitName; }
    public LocalDate getCompletedDate() { return completedDate; }
    public HabitCompletion.Status getStatus() { return status; }
    public String getNotes() { return notes; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    // Setters
    public void setId(Long id) { this.id = id; }
    public void setHabitId(Long habitId) { this.habitId = habitId; }
    public void setHabitName(String habitName) { this.habitName = habitName; }
    public void setCompletedDate(LocalDate completedDate) { this.completedDate = completedDate; }
    public void setStatus(HabitCompletion.Status status) { this.status = status; }
    public void setNotes(String notes) { this.notes = notes; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}