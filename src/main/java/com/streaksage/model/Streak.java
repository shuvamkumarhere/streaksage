package com.streaksage.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "streaks")
public class Streak implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "habit_id", nullable = false)
    @JsonBackReference
    private Habit habit;

    @Column(name = "current_streak", nullable = false)
    private long currentStreak = 0;

    @Column(name = "longest_streak", nullable = false)
    private long longestStreak = 0;

    @JsonSerialize(using = LocalDateSerializer.class)
    @JsonDeserialize(using = LocalDateDeserializer.class)
    @Column(name = "last_completed_date")
    private LocalDate lastCompletedDate;

    @JsonSerialize(using = LocalDateTimeSerializer.class)
    @JsonDeserialize(using = LocalDateTimeDeserializer.class)
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    public void preUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    // Constructors
    public Streak() {}

    // Getters
    public Long getId() { return id; }
    public Habit getHabit() { return habit; }
    public long getCurrentStreak() { return currentStreak; }
    public long getLongestStreak() { return longestStreak; }
    public LocalDate getLastCompletedDate() { return lastCompletedDate; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }

    // Setters
    public void setId(Long id) { this.id = id; }
    public void setHabit(Habit habit) { this.habit = habit; }
    public void setCurrentStreak(long currentStreak) { this.currentStreak = currentStreak; }
    public void setLongestStreak(long longestStreak) { this.longestStreak = longestStreak; }
    public void setLastCompletedDate(LocalDate date) { this.lastCompletedDate = date; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}