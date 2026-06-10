package com.streaksage.repository;

import com.streaksage.model.HabitCompletion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface HabitCompletionRepository extends JpaRepository<HabitCompletion, Long> {

    // Find a specific completion for a habit on a specific date
    Optional<HabitCompletion> findByHabitIdAndCompletedDate(Long habitId, LocalDate date);

    // Find all completions for a habit between two dates (last 30 days)
    List<HabitCompletion> findByHabitIdAndCompletedDateBetween(
        Long habitId, LocalDate start, LocalDate end
    );

    // Find all completions for a habit, newest first (for streak calculation)
    List<HabitCompletion> findByHabitIdOrderByCompletedDateDesc(Long habitId);
}