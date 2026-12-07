package com.streaksage.controller;

import com.streaksage.kafka.event.ArchivalCommand;
import com.streaksage.scheduler.ArchivalScheduler;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Operational endpoints. (No auth in this project – put behind a gateway / admin role in production.) */
@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
public class AdminController {

    private final ArchivalScheduler archivalScheduler;

    /** Trigger the archival job now instead of waiting for the nightly cron. */
    @PostMapping("/archival")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ArchivalCommand runArchival() {
        return archivalScheduler.trigger();
    }
}
