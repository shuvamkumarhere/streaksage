package com.streaksage.service;

import com.streaksage.config.CacheConfig;
import com.streaksage.dto.StreakSnapshot;
import com.streaksage.entity.Habit;
import com.streaksage.entity.Streak;
import com.streaksage.exception.NotFoundException;
import com.streaksage.kafka.event.HabitEvent;
import com.streaksage.kafka.event.HabitEventType;
import com.streaksage.repository.HabitCompletionRepository;
import com.streaksage.repository.HabitRepository;
import com.streaksage.repository.StreakRepository;
import com.streaksage.streak.StreakCalculator;
import com.streaksage.streak.StreakState;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CachePut;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Write side of streaks – invoked only by the Kafka streak consumer.
 * Updates the MySQL aggregate and, via {@link CachePut}, refreshes Redis in the same step
 * so the next API read is a cache hit.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StreakService {

    private final StreakRepository streakRepository;
    private final HabitRepository habitRepository;
    private final HabitCompletionRepository completionRepository;
    private final MetricsService metrics;

    @Transactional
    @CachePut(cacheNames = CacheConfig.STREAKS, key = "#event.habitId")
    public StreakSnapshot apply(HabitEvent event) {
        return metrics.streakUpdateTimer().record(() -> doApply(event));
    }

    private StreakSnapshot doApply(HabitEvent event) {
        Habit habit = habitRepository.findById(event.getHabitId())
                .orElseThrow(() -> new NotFoundException("Habit not found: " + event.getHabitId()));
        Streak streak = streakRepository.findById(habit.getId())
                .orElseGet(() -> new Streak(habit.getId(), event.getUserId()));

        StreakState current = toState(streak);
        StreakState next = null;
        if (event.getType() == HabitEventType.HABIT_COMPLETED) {
            next = StreakCalculator.applyCompletion(current, event.getCompletionDate());
            if (next != null) {
                metrics.streakPath("incremental");
            }
        }
        if (next == null) {
            // back-fill or undo: rebuild from the full completion history
            next = StreakCalculator.fromHistory(loadDates(habit.getId()));
            metrics.streakPath("full");
        }

        streak.setCurrentStreak(next.getCurrentStreak());
        streak.setLongestStreak(next.getLongestStreak());
        streak.setStreakStartDate(next.getStreakStartDate());
        streak.setLastCompletedDate(next.getLastCompletedDate());
        Streak saved = streakRepository.save(streak);

        log.debug("Streak updated habit={} type={} -> current={} longest={}",
                habit.getId(), event.getType(), saved.getCurrentStreak(), saved.getLongestStreak());
        return StreakSnapshot.from(saved, habit.getUser().getTimezone());
    }

    private List<LocalDate> loadDates(Long habitId) {
        return completionRepository.findAllCompletionDates(habitId).stream()
                .map(java.sql.Date::toLocalDate)
                .collect(Collectors.toList());
    }

    private static StreakState toState(Streak s) {
        return new StreakState(s.getCurrentStreak(), s.getLongestStreak(),
                s.getStreakStartDate(), s.getLastCompletedDate());
    }
}
