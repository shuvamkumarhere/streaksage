package com.streaksage.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

/** Custom business metrics exported to Prometheus (prefix {@code streaksage_}). */
@Component
public class MetricsService {

    private final MeterRegistry registry;
    private final Timer streakUpdateTimer;
    private final Timer statsRecomputeTimer;

    public MetricsService(MeterRegistry registry) {
        this.registry = registry;
        this.streakUpdateTimer = Timer.builder("streaksage.streak.update")
                .description("Time to apply a habit event to the streak aggregate")
                .publishPercentileHistogram()
                .register(registry);
        this.statsRecomputeTimer = Timer.builder("streaksage.stats.recompute")
                .description("Time to recompute a user's statistics")
                .publishPercentileHistogram()
                .register(registry);
    }

    public void eventPublished(String type, boolean success) {
        Counter.builder("streaksage.events.published")
                .tag("type", type).tag("result", success ? "success" : "failure")
                .register(registry).increment();
    }

    public void eventConsumed(String consumer, String type) {
        Counter.builder("streaksage.events.consumed")
                .tag("consumer", consumer).tag("type", type)
                .register(registry).increment();
    }

    public void streakPath(String path) {
        Counter.builder("streaksage.streak.path")
                .description("incremental vs full streak recomputations")
                .tag("path", path)
                .register(registry).increment();
    }

    public void rowsArchived(String table, long rows) {
        Counter.builder("streaksage.archival.rows")
                .tag("table", table)
                .register(registry).increment(rows);
    }

    public Timer streakUpdateTimer() {
        return streakUpdateTimer;
    }

    public Timer statsRecomputeTimer() {
        return statsRecomputeTimer;
    }
}
