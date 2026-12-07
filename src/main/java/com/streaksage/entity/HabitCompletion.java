package com.streaksage.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import javax.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "habit_completions",
        uniqueConstraints = @UniqueConstraint(name = "uk_completion_habit_date",
                columnNames = {"habit_id", "completion_date"}))
@Getter
@Setter
@NoArgsConstructor
public class HabitCompletion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "habit_id", nullable = false)
    private Long habitId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** The user's local calendar date on which the habit was completed. */
    @Column(name = "completion_date", nullable = false)
    private LocalDate completionDate;

    @CreationTimestamp
    @Column(name = "completed_at", updatable = false)
    private Instant completedAt;

    @Column(length = 255)
    private String note;
}
