package com.streaksage.service;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.kafka.event.ArchivalCommand;
import com.streaksage.repository.EventLogRepository;
import com.streaksage.repository.HabitCompletionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Moves old completions to {@code habit_completions_archive} and purges old event-log rows.
 * Works in small batches, each in its own transaction, so it never holds long locks on
 * the hot {@code habit_completions} table.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ArchivalService {

    private final HabitCompletionRepository completionRepository;
    private final EventLogRepository eventLogRepository;
    private final TransactionTemplate tx;
    private final StreakSageProperties props;
    private final MetricsService metrics;

    public void run(ArchivalCommand cmd) {
        int batch = props.getArchival().getBatchSize();

        long archived = 0;
        while (true) {
            Integer moved = tx.execute(status -> {
                List<Long> ids = completionRepository.findIdsOlderThan(cmd.getCompletionCutoff(), batch)
                        .stream().map(n -> ((Number) n).longValue()).collect(Collectors.toList());
                if (ids.isEmpty()) {
                    return 0;
                }
                completionRepository.copyToArchive(ids);
                return completionRepository.deleteByIds(ids);
            });
            if (moved == null || moved == 0) {
                break;
            }
            archived += moved;
        }

        long purged = 0;
        while (true) {
            Integer deleted = tx.execute(status ->
                    eventLogRepository.deleteOlderThan(cmd.getEventLogCutoff(), batch));
            if (deleted == null || deleted == 0) {
                break;
            }
            purged += deleted;
        }

        metrics.rowsArchived("habit_completions", archived);
        metrics.rowsArchived("event_log", purged);
        log.info("Archival {} done: {} completions archived (before {}), {} event-log rows purged (before {})",
                cmd.getCommandId(), archived, cmd.getCompletionCutoff(), purged, cmd.getEventLogCutoff());
    }
}
