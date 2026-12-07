package com.streaksage.kafka.producer;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.kafka.event.ArchivalCommand;
import com.streaksage.kafka.event.HabitEvent;
import com.streaksage.service.MetricsService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Bridges in-process domain events to Kafka.
 *
 * <p>{@code AFTER_COMMIT} guarantees we never announce a completion that was rolled back.
 * The send is asynchronous – the HTTP thread does not wait for the broker ack, so Kafka
 * latency never shows up in API latency.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HabitEventProducer {

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final StreakSageProperties props;
    private final MetricsService metrics;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onHabitEvent(HabitEvent event) {
        publish(event);
    }

    /** Direct publish – for callers that are already past their DB commit (e.g. consumers). */
    public void publish(HabitEvent event) {
        String topic = props.getKafka().getTopics().getHabitEvents();
        // key = habitId -> all events of one habit go to one partition -> strictly ordered
        String key = String.valueOf(event.getHabitId());
        kafkaTemplate.send(topic, key, event).addCallback(
                result -> {
                    metrics.eventPublished(event.getType().name(), true);
                    log.debug("Published {} habit={} -> partition {} offset {}", event.getType(), key,
                            result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
                },
                ex -> {
                    metrics.eventPublished(event.getType().name(), false);
                    log.error("Failed to publish {} for habit {}: {}", event.getType(), key, ex.getMessage());
                });
    }

    public void publishArchivalCommand(ArchivalCommand cmd) {
        kafkaTemplate.send(props.getKafka().getTopics().getArchivalCommands(), cmd.getCommandId(), cmd);
    }
}
