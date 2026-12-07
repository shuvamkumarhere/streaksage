package com.streaksage.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Slf4j
@Configuration
public class KafkaConfig {

    @Bean
    public NewTopic habitEventsTopic(StreakSageProperties props) {
        return TopicBuilder.name(props.getKafka().getTopics().getHabitEvents())
                .partitions(props.getKafka().getPartitions())
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic archivalCommandsTopic(StreakSageProperties props) {
        return TopicBuilder.name(props.getKafka().getTopics().getArchivalCommands())
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic habitEventsDlt(StreakSageProperties props) {
        // DeadLetterPublishingRecoverer sends to <topic>.DLT on the same partition number
        return TopicBuilder.name(props.getKafka().getTopics().getHabitEvents() + ".DLT")
                .partitions(props.getKafka().getPartitions())
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic archivalCommandsDlt(StreakSageProperties props) {
        return TopicBuilder.name(props.getKafka().getTopics().getArchivalCommands() + ".DLT")
                .partitions(1)
                .replicas(1)
                .build();
    }

    /**
     * Retry a failing record 3 times (1s apart), then park it on the dead-letter topic
     * so one poison message never blocks a partition. Spring Boot wires this bean into
     * the auto-configured listener container factory.
     */
    @Bean
    public CommonErrorHandler kafkaErrorHandler(KafkaTemplate<Object, Object> template) {
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(template);
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 3L));
        handler.setRetryListeners((record, ex, attempt) ->
                log.warn("Kafka record failed (attempt {}), topic={} key={}: {}",
                        attempt, record.topic(), record.key(), ex.getMessage()));
        return handler;
    }
}
