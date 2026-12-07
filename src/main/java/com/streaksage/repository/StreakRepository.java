package com.streaksage.repository;

import com.streaksage.entity.Streak;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;

public interface StreakRepository extends JpaRepository<Streak, Long> {

    /**
     * Best streak ever and number of streaks still "alive" (completed today or yesterday)
     * for a user — one scan over idx_streaks_user.
     */
    @Query(value = "SELECT COALESCE(MAX(longest_streak), 0) AS bestStreak,"
            + " COALESCE(SUM(CASE WHEN last_completed_date >= :aliveSince THEN 1 ELSE 0 END), 0) AS activeStreaks"
            + " FROM streaks WHERE user_id = :userId", nativeQuery = true)
    StreakAggregates aggregateForUser(@Param("userId") Long userId, @Param("aliveSince") LocalDate aliveSince);
}
