package com.streaksage.kafka.consumer;

import com.streaksage.kafka.event.HabitEvent;
import com.streaksage.kafka.event.HabitEventType;
import com.streaksage.kafka.producer.HabitEventProducer;
import com.streaksage.service.MetricsService;
import com.streaksage.service.StreakService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumer group #1: keeps the streaks table + Redis streak cache up to date, then announces
 * STREAK_UPDATED so analytics recomputes stats from the committed streak (no read race).
 */
@Component
@RequiredArgsConstructor
public class StreakUpdateConsumer {

    private final StreakService streakService;
    private final HabitEventProducer producer;
    private final MetricsService metrics;

    @KafkaListener(topics = "${streaksage.kafka.topics.habit-events}", groupId = "streaksage-streak-updater")
    public void onEvent(HabitEvent event) {
        if (event.affectsStreak()) {
            streakService.apply(event); // @Transactional – committed when this returns
            producer.publish(HabitEvent.of(HabitEventType.STREAK_UPDATED,
                    event.getUserId(), event.getHabitId(), event.getCompletionDate()));
        }
        metrics.eventConsumed("streak-updater", event.getType().name());
    }
}
