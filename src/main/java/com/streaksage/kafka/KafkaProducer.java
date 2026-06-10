package com.streaksage.kafka;

import com.streaksage.config.KafkaConfig;
import com.streaksage.event.HabitEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class KafkaProducer {

    private static final Logger log = LoggerFactory.getLogger(KafkaProducer.class);

    @Autowired
    private KafkaTemplate<String, HabitEvent> kafkaTemplate;

    public void sendHabitCompleted(HabitEvent event) {
        log.info("Publishing HABIT_COMPLETED event: {}", event);
        kafkaTemplate.send(KafkaConfig.HABIT_COMPLETED_TOPIC, event);
    }

    public void sendHabitSkipped(HabitEvent event) {
        log.info("Publishing HABIT_SKIPPED event: {}", event);
        kafkaTemplate.send(KafkaConfig.HABIT_SKIPPED_TOPIC, event);
    }

    public void sendHabitCreated(HabitEvent event) {
        log.info("Publishing HABIT_CREATED event: {}", event);
        kafkaTemplate.send(KafkaConfig.HABIT_CREATED_TOPIC, event);
    }

    public void sendHabitDeleted(HabitEvent event) {
        log.info("Publishing HABIT_DELETED event: {}", event);
        kafkaTemplate.send(KafkaConfig.HABIT_DELETED_TOPIC, event);
    }
}