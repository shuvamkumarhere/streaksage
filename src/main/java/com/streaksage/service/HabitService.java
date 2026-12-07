package com.streaksage.service;

import com.streaksage.dto.HabitRequest;
import com.streaksage.entity.Habit;
import com.streaksage.entity.HabitStatus;
import com.streaksage.entity.User;
import com.streaksage.exception.NotFoundException;
import com.streaksage.kafka.event.HabitEvent;
import com.streaksage.kafka.event.HabitEventType;
import com.streaksage.repository.HabitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class HabitService {

    private final HabitRepository habitRepository;
    private final UserService userService;
    /** Domain events are forwarded to Kafka only after the DB transaction commits. */
    private final ApplicationEventPublisher events;

    @Transactional
    public Habit create(Long userId, HabitRequest req) {
        User user = userService.get(userId);
        Habit habit = new Habit();
        habit.setUser(user);
        habit.setName(req.getName());
        habit.setDescription(req.getDescription());
        Habit saved = habitRepository.save(habit);
        events.publishEvent(HabitEvent.of(HabitEventType.HABIT_CREATED, userId, saved.getId(), null));
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Habit> list(Long userId, HabitStatus status) {
        userService.get(userId);
        return status == null
                ? habitRepository.findByUserIdOrderByCreatedAtDesc(userId)
                : habitRepository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, status);
    }

    @Transactional(readOnly = true)
    public Habit getOwned(Long userId, Long habitId) {
        return habitRepository.findByIdAndUserId(habitId, userId)
                .orElseThrow(() -> new NotFoundException("Habit " + habitId + " not found for user " + userId));
    }

    @Transactional
    public Habit update(Long userId, Long habitId, HabitRequest req) {
        Habit habit = getOwned(userId, habitId);
        habit.setName(req.getName());
        habit.setDescription(req.getDescription());
        events.publishEvent(HabitEvent.of(HabitEventType.HABIT_UPDATED, userId, habitId, null));
        return habit;
    }

    /** Soft delete: history and streak are kept, the habit stops counting as "active". */
    @Transactional
    public Habit archive(Long userId, Long habitId) {
        Habit habit = getOwned(userId, habitId);
        if (habit.isActive()) {
            habit.setStatus(HabitStatus.ARCHIVED);
            habit.setArchivedAt(Instant.now());
            events.publishEvent(HabitEvent.of(HabitEventType.HABIT_ARCHIVED, userId, habitId, null));
        }
        return habit;
    }
}
