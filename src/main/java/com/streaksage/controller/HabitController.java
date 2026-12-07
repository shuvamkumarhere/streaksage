package com.streaksage.controller;

import com.streaksage.dto.HabitRequest;
import com.streaksage.dto.HabitResponse;
import com.streaksage.dto.StreakResponse;
import com.streaksage.entity.HabitStatus;
import com.streaksage.service.HabitService;
import com.streaksage.service.StreakQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/users/{userId}/habits")
@RequiredArgsConstructor
public class HabitController {

    private final HabitService habitService;
    private final StreakQueryService streakQueryService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HabitResponse create(@PathVariable Long userId, @Valid @RequestBody HabitRequest req) {
        return HabitResponse.from(habitService.create(userId, req));
    }

    @GetMapping
    public List<HabitResponse> list(@PathVariable Long userId,
                                    @RequestParam(required = false) HabitStatus status) {
        return habitService.list(userId, status).stream().map(HabitResponse::from).collect(Collectors.toList());
    }

    @GetMapping("/{habitId}")
    public HabitResponse get(@PathVariable Long userId, @PathVariable Long habitId) {
        return HabitResponse.from(habitService.getOwned(userId, habitId));
    }

    @PutMapping("/{habitId}")
    public HabitResponse update(@PathVariable Long userId, @PathVariable Long habitId,
                                @Valid @RequestBody HabitRequest req) {
        return HabitResponse.from(habitService.update(userId, habitId, req));
    }

    /** Soft delete (archive). History and streak are preserved. */
    @DeleteMapping("/{habitId}")
    public HabitResponse archive(@PathVariable Long userId, @PathVariable Long habitId) {
        return HabitResponse.from(habitService.archive(userId, habitId));
    }

    /** Served from Redis (pre-computed by the streak consumer). */
    @GetMapping("/{habitId}/streak")
    public StreakResponse streak(@PathVariable Long userId, @PathVariable Long habitId) {
        return streakQueryService.getStreak(userId, habitId);
    }
}
