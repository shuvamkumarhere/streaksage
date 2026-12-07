package com.streaksage.entity;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import javax.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

/** Pre-computed per-user statistics. Written by the analytics consumer. */
@Entity
@Table(name = "user_stats")
@Getter
@Setter
@NoArgsConstructor
public class UserStats {

    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "total_habits", nullable = false)
    private int totalHabits;

    @Column(name = "active_habits", nullable = false)
    private int activeHabits;

    @Column(name = "total_completions", nullable = false)
    private long totalCompletions;

    @Column(name = "completions_last_7d", nullable = false)
    private int completionsLast7d;

    @Column(name = "completions_last_30d", nullable = false)
    private int completionsLast30d;

    @Column(name = "completion_rate_30d", nullable = false, precision = 5, scale = 2)
    private BigDecimal completionRate30d = BigDecimal.ZERO;

    @Column(name = "best_streak", nullable = false)
    private int bestStreak;

    @Column(name = "active_streaks", nullable = false)
    private int activeStreaks;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public UserStats(Long userId) {
        this.userId = userId;
    }
}
