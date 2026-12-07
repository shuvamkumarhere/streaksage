package com.streaksage.kafka.event;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

/** Published by the nightly scheduler, executed by the archival consumer. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ArchivalCommand {

    private String commandId;
    /** Completions with completion_date strictly before this date are archived. */
    private LocalDate completionCutoff;
    /** Event-log rows older than this instant are purged. */
    private Instant eventLogCutoff;
    private Instant requestedAt;
}
