package com.streaksage.kafka;

import com.streaksage.config.KafkaConfig;
import com.streaksage.event.HabitEvent;
import com.streaksage.model.Habit;
import com.streaksage.model.Streak;
import com.streaksage.repository.HabitRepository;
import com.streaksage.repository.StreakRepository;
import com.streaksage.service.RedisCacheService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;

@Component
public class StreakConsumer {

    private static final Logger log = LoggerFactory.getLogger(StreakConsumer.class);

    @Autowired
    private StreakRepository streakRepository;

    @Autowired
    private HabitRepository habitRepository;

    @Autowired
    private RedisCacheService redisCacheService;

    // Listens to habit-completed topic
    @KafkaListener(topics = KafkaConfig.HABIT_COMPLETED_TOPIC,
            groupId = "streaksage-group")
    public void handleHabitCompleted(HabitEvent event) {
        log.info("Received HABIT_COMPLETED event: {}", event);

        Long habitId = event.getHabitId();
        LocalDate completedDate = event.getEventDate();

        // Get or create streak for this habit
        Streak streak = streakRepository.findByHabitId(habitId)
                .orElseGet(() -> createNewStreak(habitId));

        LocalDate lastCompleted = streak.getLastCompletedDate();

        if (lastCompleted == null) {
            // First ever completion
            streak.setCurrentStreak(1);
            streak.setLongestStreak(1);
        } else if (lastCompleted.equals(completedDate.minusDays(1))) {
            // Consecutive day → increment streak
            long newStreak = streak.getCurrentStreak() + 1;
            streak.setCurrentStreak(newStreak);
            if (newStreak > streak.getLongestStreak()) {
                streak.setLongestStreak(newStreak);
            }
        } else if (lastCompleted.equals(completedDate)) {
            // Already completed today → do nothing
            return;
        } else {
            // Streak broken → reset to 1
            streak.setCurrentStreak(1);
        }

        streak.setLastCompletedDate(completedDate);
        streakRepository.save(streak);

        // Invalidate Redis cache so next read gets fresh data
        redisCacheService.invalidateStreak(habitId);

        log.info("Streak updated for habit {}: current={}, longest={}",
                habitId, streak.getCurrentStreak(), streak.getLongestStreak());
    }

    // Listens to habit-skipped topic
    @KafkaListener(topics = KafkaConfig.HABIT_SKIPPED_TOPIC,
            groupId = "streaksage-group")
    public void handleHabitSkipped(HabitEvent event) {
        log.info("Received HABIT_SKIPPED event: {}", event);

        Long habitId = event.getHabitId();

        // Break the streak
        Streak streak = streakRepository.findByHabitId(habitId)
                .orElseGet(() -> createNewStreak(habitId));

        streak.setCurrentStreak(0);
        streakRepository.save(streak);

        // Invalidate Redis cache
        redisCacheService.invalidateStreak(habitId);

        log.info("Streak broken for habit {}", habitId);
    }

    // Listens to habit-created topic
    @KafkaListener(topics = KafkaConfig.HABIT_CREATED_TOPIC,
            groupId = "streaksage-group")
    public void handleHabitCreated(HabitEvent event) {
        log.info("Received HABIT_CREATED event: {}", event);
        // Initialize streak for new habit
        createNewStreak(event.getHabitId());
    }

    // Listens to habit-deleted topic
    @KafkaListener(topics = KafkaConfig.HABIT_DELETED_TOPIC,
            groupId = "streaksage-group")
    public void handleHabitDeleted(HabitEvent event) {
        log.info("Received HABIT_DELETED event: {}", event);
        Long habitId = event.getHabitId();

        // Delete streak from DB
        streakRepository.findByHabitId(habitId)
                .ifPresent(streakRepository::delete);

        // Delete from Redis cache
        redisCacheService.invalidateStreak(habitId);
    }

    // Helper to create new streak
    private Streak createNewStreak(Long habitId) {
        Habit habit = habitRepository.findById(habitId)
                .orElseThrow(() -> new RuntimeException("Habit not found: " + habitId));

        Streak streak = new Streak();
        streak.setHabit(habit);
        streak.setCurrentStreak(0);
        streak.setLongestStreak(0);
        return streakRepository.save(streak);
    }
}