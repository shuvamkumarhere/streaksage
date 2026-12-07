package com.streaksage.service;

import com.streaksage.config.CacheConfig;
import com.streaksage.dto.UserStatsResponse;
import com.streaksage.entity.Habit;
import com.streaksage.entity.User;
import com.streaksage.entity.UserStats;
import com.streaksage.repository.CompletionCounts;
import com.streaksage.repository.HabitCompletionRepository;
import com.streaksage.repository.HabitRepository;
import com.streaksage.repository.StreakAggregates;
import com.streaksage.repository.StreakRepository;
import com.streaksage.repository.UserStatsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * User statistics. Recomputed asynchronously by the analytics consumer after every habit
 * event (and written straight into Redis via @CachePut); the API only ever reads.
 */
@Service
@RequiredArgsConstructor
public class StatsService {

    private final UserService userService;
    private final HabitRepository habitRepository;
    private final HabitCompletionRepository completionRepository;
    private final StreakRepository streakRepository;
    private final UserStatsRepository userStatsRepository;
    private final MetricsService metrics;
    private final Clock clock;

    /** Redis first; on a miss read the pre-computed row, computing it only if it never existed. */
    @Cacheable(cacheNames = CacheConfig.USER_STATS, key = "#userId")
    @Transactional
    public UserStatsResponse getStats(Long userId) {
        userService.get(userId); // 404 for unknown users
        return userStatsRepository.findById(userId)
                .map(UserStatsResponse::from)
                .orElseGet(() -> compute(userId));
    }

    @CachePut(cacheNames = CacheConfig.USER_STATS, key = "#userId")
    @Transactional
    public UserStatsResponse recompute(Long userId) {
        return metrics.statsRecomputeTimer().record(() -> compute(userId));
    }

    private UserStatsResponse compute(Long userId) {
        User user = userService.get(userId);
        ZoneId zone = user.zoneId();
        LocalDate today = LocalDate.now(clock.withZone(zone));

        List<Habit> habits = habitRepository.findByUserIdOrderByCreatedAtDesc(userId);
        int active = 0;
        long expected30 = 0; // completion opportunities in the last 30 days across active habits
        for (Habit h : habits) {
            if (h.isActive()) {
                active++;
                LocalDate created = h.getCreatedAt().atZone(zone).toLocalDate();
                long days = ChronoUnit.DAYS.between(created, today) + 1;
                expected30 += Math.max(0, Math.min(30, days));
            }
        }

        // single index range scan for total / 7d / 30d
        CompletionCounts counts = completionRepository.countCompletions(
                userId, today.minusDays(6), today.minusDays(29));
        long total = counts.getTotal().longValue() + completionRepository.countArchivedCompletions(userId);
        int last7 = counts.getLast7().intValue();
        int last30 = counts.getLast30().intValue();

        StreakAggregates streaks = streakRepository.aggregateForUser(userId, today.minusDays(1));

        BigDecimal rate = expected30 == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(last30 * 100.0 / expected30).min(BigDecimal.valueOf(100))
                .setScale(2, RoundingMode.HALF_UP);

        UserStats stats = userStatsRepository.findById(userId).orElseGet(() -> new UserStats(userId));
        stats.setTotalHabits(habits.size());
        stats.setActiveHabits(active);
        stats.setTotalCompletions(total);
        stats.setCompletionsLast7d(last7);
        stats.setCompletionsLast30d(last30);
        stats.setCompletionRate30d(rate);
        stats.setBestStreak(streaks.getBestStreak().intValue());
        stats.setActiveStreaks(streaks.getActiveStreaks().intValue());
        return UserStatsResponse.from(userStatsRepository.save(stats));
    }
}
