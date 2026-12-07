package com.streaksage.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import javax.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Pre-computed streak aggregate for one habit. Written only by the Kafka
 * streak consumer; read (through Redis) by the API.
 */
@Entity
@Table(name = "streaks")
@Getter
@Setter
@NoArgsConstructor
public class Streak {

    @Id
    @Column(name = "habit_id")
    private Long habitId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** Length of the consecutive-day run that ends on {@link #lastCompletedDate}. */
    @Column(name = "current_streak", nullable = false)
    private int currentStreak;

    @Column(name = "longest_streak", nullable = false)
    private int longestStreak;

    @Column(name = "streak_start_date")
    private LocalDate streakStartDate;

    @Column(name = "last_completed_date")
    private LocalDate lastCompletedDate;

    @Version
    private long version;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public Streak(Long habitId, Long userId) {
        this.habitId = habitId;
        this.userId = userId;
    }
}
