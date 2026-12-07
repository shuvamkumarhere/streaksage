package com.streaksage.kafka.consumer;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.streaksage.entity.EventLog;
import com.streaksage.kafka.event.HabitEvent;
import com.streaksage.repository.EventLogRepository;
import com.streaksage.service.MetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Consumer group #3: writes every event to the append-only event_log (idempotent on eventId). */
@Slf4j
@Component
@RequiredArgsConstructor
public class EventLogConsumer {

    private final EventLogRepository eventLogRepository;
    private final ObjectMapper objectMapper;
    private final MetricsService metrics;

    @KafkaListener(topics = "${streaksage.kafka.topics.habit-events}", groupId = "streaksage-event-logger")
    public void onEvent(HabitEvent event) throws JsonProcessingException {
        if (eventLogRepository.existsByEventId(event.getEventId())) {
            log.debug("Duplicate event {} ignored", event.getEventId());
            return;
        }
        EventLog row = new EventLog();
        row.setEventId(event.getEventId());
        row.setEventType(event.getType().name());
        row.setUserId(event.getUserId());
        row.setHabitId(event.getHabitId());
        row.setPayload(objectMapper.writeValueAsString(event));
        row.setOccurredAt(event.getOccurredAt());
        try {
            eventLogRepository.save(row);
        } catch (DataIntegrityViolationException dup) {
            log.debug("Duplicate event {} ignored (race)", event.getEventId());
        }
        metrics.eventConsumed("event-logger", event.getType().name());
    }
}
