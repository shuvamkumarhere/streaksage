package com.streaksage.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(
        name = "habit_completions",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = {"habit_id", "completed_date"})
        }
)
public class HabitCompletion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "habit_id", nullable = false)
    private Habit habit;

    @JsonSerialize(using = LocalDateSerializer.class)
    @JsonDeserialize(using = LocalDateDeserializer.class)
    @Column(name = "completed_date", nullable = false)
    private LocalDate completedDate;

    @JsonSerialize(using = LocalDateTimeSerializer.class)
    @JsonDeserialize(using = LocalDateTimeDeserializer.class)
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;          // ← new!

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.COMPLETED;        // ← new!

    @Column(length = 500)
    private String notes;                            // ← new!

    public enum Status {
        COMPLETED,
        SKIPPED,
        FAILED
    }

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }

    // Constructors
    public HabitCompletion() {}

    // Builder
    public static Builder builder() { return new Builder(); }

    public static class Builder {
        private Long id;
        private Habit habit;
        private LocalDate completedDate;
        private Status status = Status.COMPLETED;
        private String notes;

        public Builder habit(Habit habit) { this.habit = habit; return this; }
        public Builder completedDate(LocalDate date) { this.completedDate = date; return this; }
        public Builder status(Status status) { this.status = status; return this; }
        public Builder notes(String notes) { this.notes = notes; return this; }

        public HabitCompletion build() {
            HabitCompletion c = new HabitCompletion();
            c.setHabit(habit);
            c.setCompletedDate(completedDate);
            c.setStatus(status);
            c.setNotes(notes);
            return c;
        }
    }

    // Getters
    public Long getId() { return id; }
    public Habit getHabit() { return habit; }
    public LocalDate getCompletedDate() { return completedDate; }
    public Status getStatus() { return status; }
    public String getNotes() { return notes; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    // Setters
    public void setId(Long id) { this.id = id; }
    public void setHabit(Habit habit) { this.habit = habit; }
    public void setCompletedDate(LocalDate date) { this.completedDate = date; }
    public void setStatus(Status status) { this.status = status; }
    public void setNotes(String notes) { this.notes = notes; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}