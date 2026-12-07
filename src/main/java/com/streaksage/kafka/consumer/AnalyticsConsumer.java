package com.streaksage.kafka.consumer;

import com.streaksage.kafka.event.HabitEvent;
import com.streaksage.service.MetricsService;
import com.streaksage.service.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumer group #2: recomputes the user's statistics and pushes them into Redis.
 * Completion events are handled via the STREAK_UPDATED event that follows them.
 */
@Component
@RequiredArgsConstructor
public class AnalyticsConsumer {

    private final StatsService statsService;
    private final MetricsService metrics;

    @KafkaListener(topics = "${streaksage.kafka.topics.habit-events}", groupId = "streaksage-analytics")
    public void onEvent(HabitEvent event) {
        if (event.triggersStatsRecompute()) {
            statsService.recompute(event.getUserId());
        }
        metrics.eventConsumed("analytics", event.getType().name());
    }
}
