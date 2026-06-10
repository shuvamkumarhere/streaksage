package com.streaksage.dto;

import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.streaksage.model.Habit;

import java.time.LocalDateTime;

public class HabitDTO {

    private Long id;
    private String name;
    private String description;
    private String color;
    private Habit.Frequency frequency;
    private boolean isArchived;

    @JsonSerialize(using = LocalDateTimeSerializer.class)
    @JsonDeserialize(using = LocalDateTimeDeserializer.class)
    private LocalDateTime createdAt;

    // current streak included for convenience!
    private long currentStreak;
    private long longestStreak;

    // Constructor that converts Habit → DTO
    public static HabitDTO fromEntity(Habit habit) {
        HabitDTO dto = new HabitDTO();
        dto.setId(habit.getId());
        dto.setName(habit.getName());
        dto.setDescription(habit.getDescription());
        dto.setColor(habit.getColor());
        dto.setFrequency(habit.getFrequency());
        dto.setArchived(habit.isArchived());
        dto.setCreatedAt(habit.getCreatedAt());

        // Include streak if available
        if (habit.getStreak() != null) {
            dto.setCurrentStreak(habit.getStreak().getCurrentStreak());
            dto.setLongestStreak(habit.getStreak().getLongestStreak());
        }

        return dto;
    }

    // Getters
    public Long getId() { return id; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getColor() { return color; }
    public Habit.Frequency getFrequency() { return frequency; }
    public boolean isArchived() { return isArchived; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public long getCurrentStreak() { return currentStreak; }
    public long getLongestStreak() { return longestStreak; }

    // Setters
    public void setId(Long id) { this.id = id; }
    public void setName(String name) { this.name = name; }
    public void setDescription(String description) { this.description = description; }
    public void setColor(String color) { this.color = color; }
    public void setFrequency(Habit.Frequency frequency) { this.frequency = frequency; }
    public void setArchived(boolean archived) { this.isArchived = archived; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public void setCurrentStreak(long currentStreak) { this.currentStreak = currentStreak; }
    public void setLongestStreak(long longestStreak) { this.longestStreak = longestStreak; }
}