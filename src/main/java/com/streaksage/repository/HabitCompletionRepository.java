package com.streaksage.repository;

import com.streaksage.entity.HabitCompletion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface HabitCompletionRepository extends JpaRepository<HabitCompletion, Long> {

    boolean existsByHabitIdAndCompletionDate(Long habitId, LocalDate date);

    Optional<HabitCompletion> findByHabitIdAndCompletionDate(Long habitId, LocalDate date);

    /** History page for one habit; served by uk_completion_habit_date (habit_id, completion_date). */
    Page<HabitCompletion> findByHabitIdAndCompletionDateBetweenOrderByCompletionDateDesc(
            Long habitId, LocalDate from, LocalDate to, Pageable pageable);

    /**
     * All distinct completion dates for a habit (live + archived), ascending.
     * Used for a full streak re-computation (back-fill / undo).
     */
    @Query(value = "SELECT d FROM ("
            + " SELECT completion_date AS d FROM habit_completions WHERE habit_id = :habitId"
            + " UNION"
            + " SELECT completion_date AS d FROM habit_completions_archive WHERE habit_id = :habitId"
            + ") t ORDER BY d", nativeQuery = true)
    List<java.sql.Date> findAllCompletionDates(@Param("habitId") Long habitId);

    /**
     * Total / last-7-days / last-30-days completion counts for a user in ONE index range scan
     * over idx_completion_user_date instead of three separate COUNT queries.
     */
    @Query(value = "SELECT COUNT(*) AS total,"
            + " COALESCE(SUM(CASE WHEN completion_date >= :since7 THEN 1 ELSE 0 END), 0) AS last7,"
            + " COALESCE(SUM(CASE WHEN completion_date >= :since30 THEN 1 ELSE 0 END), 0) AS last30"
            + " FROM habit_completions WHERE user_id = :userId", nativeQuery = true)
    CompletionCounts countCompletions(@Param("userId") Long userId,
                                      @Param("since7") LocalDate since7,
                                      @Param("since30") LocalDate since30);

    @Query(value = "SELECT COUNT(*) FROM habit_completions_archive WHERE user_id = :userId", nativeQuery = true)
    long countArchivedCompletions(@Param("userId") Long userId);

    // ----- archival -----

    @Query(value = "SELECT id FROM habit_completions WHERE completion_date < :cutoff ORDER BY id LIMIT :limit",
            nativeQuery = true)
    List<Number> findIdsOlderThan(@Param("cutoff") LocalDate cutoff, @Param("limit") int limit);

    @Modifying
    @Query(value = "INSERT IGNORE INTO habit_completions_archive"
            + " (id, habit_id, user_id, completion_date, completed_at, note)"
            + " SELECT id, habit_id, user_id, completion_date, completed_at, note"
            + " FROM habit_completions WHERE id IN (:ids)", nativeQuery = true)
    int copyToArchive(@Param("ids") List<Long> ids);

    @Modifying
    @Query(value = "DELETE FROM habit_completions WHERE id IN (:ids)", nativeQuery = true)
    int deleteByIds(@Param("ids") List<Long> ids);
}
