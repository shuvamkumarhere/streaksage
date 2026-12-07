package com.streaksage.service;

import com.streaksage.config.StreakSageProperties;
import com.streaksage.dto.CompletionRequest;
import com.streaksage.entity.Habit;
import com.streaksage.entity.HabitCompletion;
import com.streaksage.exception.BadRequestException;
import com.streaksage.exception.ConflictException;
import com.streaksage.exception.NotFoundException;
import com.streaksage.kafka.event.HabitEvent;
import com.streaksage.kafka.event.HabitEventType;
import com.streaksage.repository.HabitCompletionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * The hot write path. It only does the minimum synchronous work – validate and insert
 * one row – then emits an event. Streaks, stats and the audit log are updated
 * asynchronously by Kafka consumers, keeping API latency flat.
 */
@Service
@RequiredArgsConstructor
public class CompletionService {

    private final HabitService habitService;
    private final HabitCompletionRepository completionRepository;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final StreakSageProperties props;

    @Transactional
    public HabitCompletion complete(Long userId, Long habitId, CompletionRequest req) {
        Habit habit = habitService.getOwned(userId, habitId);
        if (!habit.isActive()) {
            throw new BadRequestException("Habit " + habitId + " is archived");
        }
        ZoneId zone = habit.getUser().zoneId();
        LocalDate today = LocalDate.now(clock.withZone(zone));
        LocalDate date = req.getDate() != null ? req.getDate() : today;

        if (date.isAfter(today)) {
            throw new BadRequestException("Cannot complete a habit in the future: " + date);
        }
        int maxBackfill = props.getCompletion().getMaxBackfillDays();
        if (date.isBefore(today.minusDays(maxBackfill))) {
            throw new BadRequestException("Back-fill is limited to " + maxBackfill + " days (got " + date + ")");
        }
        if (completionRepository.existsByHabitIdAndCompletionDate(habitId, date)) {
            throw new ConflictException("Habit " + habitId + " already completed on " + date);
        }

        HabitCompletion completion = new HabitCompletion();
        completion.setHabitId(habitId);
        completion.setUserId(userId);
        completion.setCompletionDate(date);
        completion.setNote(req.getNote());
        // saveAndFlush so a concurrent duplicate trips the unique key inside this request (-> 409)
        HabitCompletion saved = completionRepository.saveAndFlush(completion);

        events.publishEvent(HabitEvent.of(HabitEventType.HABIT_COMPLETED, userId, habitId, date));
        return saved;
    }

    @Transactional
    public void undo(Long userId, Long habitId, LocalDate date) {
        habitService.getOwned(userId, habitId);
        HabitCompletion completion = completionRepository.findByHabitIdAndCompletionDate(habitId, date)
                .orElseThrow(() -> new NotFoundException("No completion for habit " + habitId + " on " + date));
        completionRepository.delete(completion);
        events.publishEvent(HabitEvent.of(HabitEventType.COMPLETION_UNDONE, userId, habitId, date));
    }

    @Transactional(readOnly = true)
    public Page<HabitCompletion> history(Long userId, Long habitId, LocalDate from, LocalDate to,
                                         int page, int size) {
        Habit habit = habitService.getOwned(userId, habitId);
        LocalDate today = LocalDate.now(clock.withZone(habit.getUser().zoneId()));
        LocalDate end = to != null ? to : today;
        LocalDate start = from != null ? from : end.minusDays(89);
        if (start.isAfter(end)) {
            throw new BadRequestException("'from' must be on or before 'to'");
        }
        return completionRepository.findByHabitIdAndCompletionDateBetweenOrderByCompletionDateDesc(
                habitId, start, end, PageRequest.of(page, Math.min(size, 200)));
    }
}
