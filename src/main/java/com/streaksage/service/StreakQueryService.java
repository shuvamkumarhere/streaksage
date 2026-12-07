package com.streaksage.service;

import com.streaksage.config.CacheConfig;
import com.streaksage.dto.StreakResponse;
import com.streaksage.dto.StreakSnapshot;
import com.streaksage.entity.Habit;
import com.streaksage.exception.NotFoundException;
import com.streaksage.repository.HabitRepository;
import com.streaksage.repository.StreakRepository;
import com.streaksage.streak.StreakCalculator;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Read side of streaks. {@link #snapshot} is cached in Redis (key = habitId); the
 * "is the streak still alive today?" adjustment is applied on top of the cached value,
 * so cache entries never need to be invalidated at midnight.
 */
@Service
@RequiredArgsConstructor
public class StreakQueryService {

    private final StreakRepository streakRepository;
    private final HabitRepository habitRepository;
    private final Clock clock;
    /** Self-reference through the Spring proxy so the @Cacheable call is intercepted. */
    @Lazy
    @Autowired
    private StreakQueryService self;

    public StreakResponse getStreak(Long userId, Long habitId) {
        StreakSnapshot s = self.snapshot(habitId);
        if (!s.getUserId().equals(userId)) {
            // ownership check done against the cached value – no extra MySQL read
            throw new NotFoundException("Habit " + habitId + " not found for user " + userId);
        }
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(s.getTimezone())));
        LocalDate last = s.getLastCompletedDate();
        return StreakResponse.builder()
                .habitId(habitId)
                .currentStreak(StreakCalculator.effectiveCurrentStreak(s.getCurrentStreak(), last, today))
                .longestStreak(s.getLongestStreak())
                .streakStartDate(s.getStreakStartDate())
                .lastCompletedDate(last)
                .completedToday(last != null && last.isEqual(today))
                .atRisk(last != null && last.isEqual(today.minusDays(1)))
                .build();
    }

    /** Cache miss path: one MySQL read of the habit (+user) and its streak row. */
    @Cacheable(cacheNames = CacheConfig.STREAKS, key = "#habitId")
    @Transactional(readOnly = true)
    public StreakSnapshot snapshot(Long habitId) {
        Habit habit = habitRepository.findById(habitId)
                .orElseThrow(() -> new NotFoundException("Habit not found: " + habitId));
        String tz = habit.getUser().getTimezone();
        Long userId = habit.getUser().getId();
        return streakRepository.findById(habitId)
                .map(s -> StreakSnapshot.from(s, tz))
                .orElseGet(() -> StreakSnapshot.empty(habitId, userId, tz));
    }
}
