package com.streaksage.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    // Topic names as constants
    public static final String HABIT_COMPLETED_TOPIC = "habit-completed";
    public static final String HABIT_SKIPPED_TOPIC = "habit-skipped";
    public static final String HABIT_CREATED_TOPIC = "habit-created";
    public static final String HABIT_DELETED_TOPIC = "habit-deleted";

    @Bean
    public NewTopic habitCompletedTopic() {
        return TopicBuilder.name(HABIT_COMPLETED_TOPIC)
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic habitSkippedTopic() {
        return TopicBuilder.name(HABIT_SKIPPED_TOPIC)
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic habitCreatedTopic() {
        return TopicBuilder.name(HABIT_CREATED_TOPIC)
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic habitDeletedTopic() {
        return TopicBuilder.name(HABIT_DELETED_TOPIC)
                .partitions(1)
                .replicas(1)
                .build();
    }
}