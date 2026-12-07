package com.streaksage.kafka.consumer;

import com.streaksage.kafka.event.ArchivalCommand;
import com.streaksage.service.ArchivalService;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumer group #4: runs archival jobs off the request path. The topic has one partition
 * and the listener concurrency is 1, so two archival runs never overlap.
 */
@Component
@RequiredArgsConstructor
public class ArchivalConsumer {

    private final ArchivalService archivalService;

    @KafkaListener(topics = "${streaksage.kafka.topics.archival-commands}", groupId = "streaksage-archival",
            concurrency = "1")
    public void onCommand(ArchivalCommand cmd) {
        archivalService.run(cmd);
    }
}
