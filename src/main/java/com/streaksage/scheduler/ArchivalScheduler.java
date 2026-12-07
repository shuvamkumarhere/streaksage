package com.streaksage.scheduler;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.kafka.event.ArchivalCommand;
import com.streaksage.kafka.producer.HabitEventProducer;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Nightly trigger. It only *publishes* a command; the heavy lifting happens in the
 * archival consumer so the scheduler thread is never blocked.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ArchivalScheduler {

    private final HabitEventProducer producer;
    private final StreakSageProperties props;
    private final Clock clock;

    @Scheduled(cron = "${streaksage.archival.cron}", zone = "UTC")
    public void nightly() {
        if (props.getArchival().isEnabled()) {
            trigger();
        }
    }

    public ArchivalCommand trigger() {
        StreakSageProperties.Archival cfg = props.getArchival();
        Instant now = clock.instant();
        ArchivalCommand cmd = new ArchivalCommand(
                UUID.randomUUID().toString(),
                LocalDate.now(clock).minusDays(cfg.getCompletionRetentionDays()),
                now.minus(cfg.getEventLogRetentionDays(), ChronoUnit.DAYS),
                now);
        producer.publishArchivalCommand(cmd);
        log.info("Archival command {} published", cmd.getCommandId());
        return cmd;
    }
}
