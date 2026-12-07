package com.streaksage.controller;

import com.streaksage.dto.CompletionRequest;
import com.streaksage.dto.CompletionResponse;
import com.streaksage.dto.PageResponse;
import com.streaksage.service.CompletionService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/users/{userId}/habits/{habitId}/completions")
@RequiredArgsConstructor
public class CompletionController {

    private final CompletionService completionService;

    /** Mark done (today by default). Returns immediately; streak/stats update asynchronously. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CompletionResponse complete(@PathVariable Long userId, @PathVariable Long habitId,
                                       @Valid @RequestBody(required = false) CompletionRequest req) {
        return CompletionResponse.from(
                completionService.complete(userId, habitId, req != null ? req : new CompletionRequest()));
    }

    @DeleteMapping("/{date}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void undo(@PathVariable Long userId, @PathVariable Long habitId,
                     @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        completionService.undo(userId, habitId, date);
    }

    @GetMapping
    public PageResponse<CompletionResponse> history(
            @PathVariable Long userId, @PathVariable Long habitId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size) {
        return PageResponse.from(completionService.history(userId, habitId, from, to, page, size),
                CompletionResponse::from);
    }
}
