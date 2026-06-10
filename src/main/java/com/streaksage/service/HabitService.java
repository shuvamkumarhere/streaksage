package com.streaksage.service;

import com.streaksage.config.KafkaConfig;
import com.streaksage.dto.HabitCompletionDTO;
import com.streaksage.dto.HabitDTO;
import com.streaksage.event.HabitEvent;
import com.streaksage.kafka.KafkaProducer;
import com.streaksage.model.Habit;
import com.streaksage.model.HabitCompletion;
import com.streaksage.model.Streak;
import com.streaksage.repository.HabitCompletionRepository;
import com.streaksage.repository.HabitRepository;
import com.streaksage.repository.StreakRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Service
public class HabitService {

    @Autowired
    private HabitRepository habitRepository;

    @Autowired
    private HabitCompletionRepository completionRepository;

    @Autowired
    private StreakRepository streakRepository;

    @Autowired
    private KafkaProducer kafkaProducer;

    @Autowired
    private RedisCacheService redisCacheService;

    // ─── HABIT CRUD ───────────────────────────────────────────

    public List<HabitDTO> getAllHabits() {
        return habitRepository.findByDeletedAtIsNull()
                .stream()
                .map(HabitDTO::fromEntity)    // ← convert each Habit to HabitDTO
                .collect(java.util.stream.Collectors.toList());
    }

    public HabitDTO     createHabit(Habit habit) {
        Habit saved = habitRepository.save(habit);
        kafkaProducer.sendHabitCreated(
                new HabitEvent(saved.getId(), "CREATED", LocalDate.now())
        );
        return HabitDTO.fromEntity(saved);
    }

    public HabitDTO updateHabit(Long id, Habit updated) {
        Habit habit = habitRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Habit not found"));
        habit.setName(updated.getName());
        habit.setDescription(updated.getDescription());
        habit.setColor(updated.getColor());
        habit.setFrequency(updated.getFrequency());
        return HabitDTO.fromEntity(habitRepository.save(habit));
    }

    public void deleteHabit(Long id) {
        Habit habit = habitRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Habit not found"));

        // Soft delete — just set deletedAt!
        habit.setDeletedAt(java.time.LocalDateTime.now());
        habitRepository.save(habit);

        // Publish HABIT_DELETED event to Kafka
        kafkaProducer.sendHabitDeleted(
                new HabitEvent(id, "DELETED", LocalDate.now())
        );
    }

    public Habit archiveHabit(Long id) {
        Habit habit = habitRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Habit not found"));
        habit.setArchived(true);
        return habitRepository.save(habit);
    }

    // ─── COMPLETIONS ──────────────────────────────────────────

    public void markComplete(Long habitId, String notes) {
        LocalDate today = LocalDate.now();

        // Check if already logged today
        Optional<HabitCompletion> existing =
                completionRepository.findByHabitIdAndCompletedDate(habitId, today);

        if (existing.isPresent()) {
            // Update existing entry
            HabitCompletion completion = existing.get();
            completion.setStatus(HabitCompletion.Status.COMPLETED);
            completion.setNotes(notes);
            completionRepository.save(completion);
        } else {
            // Create new entry
            Habit habit = habitRepository.findById(habitId)
                    .orElseThrow(() -> new RuntimeException("Habit not found"));

            HabitCompletion completion = HabitCompletion.builder()
                    .habit(habit)
                    .completedDate(today)
                    .status(HabitCompletion.Status.COMPLETED)
                    .notes(notes)
                    .build();

            completionRepository.save(completion);
        }

        // Publish HABIT_COMPLETED event to Kafka
        // Kafka consumer will update streak + invalidate Redis cache
        kafkaProducer.sendHabitCompleted(
                new HabitEvent(habitId, "COMPLETED", today, notes)
        );
    }

    public void markSkipped(Long habitId, String notes) {
        LocalDate today = LocalDate.now();

        Optional<HabitCompletion> existing =
                completionRepository.findByHabitIdAndCompletedDate(habitId, today);

        if (existing.isPresent()) {
            HabitCompletion completion = existing.get();
            completion.setStatus(HabitCompletion.Status.SKIPPED);
            completion.setNotes(notes);
            completionRepository.save(completion);
        } else {
            Habit habit = habitRepository.findById(habitId)
                    .orElseThrow(() -> new RuntimeException("Habit not found"));

            HabitCompletion completion = HabitCompletion.builder()
                    .habit(habit)
                    .completedDate(today)
                    .status(HabitCompletion.Status.SKIPPED)
                    .notes(notes)
                    .build();

            completionRepository.save(completion);
        }

        // Publish HABIT_SKIPPED event to Kafka
        kafkaProducer.sendHabitSkipped(
                new HabitEvent(habitId, "SKIPPED", today, notes)
        );
    }

    public void markFailed(Long habitId, String notes) {
        LocalDate today = LocalDate.now();

        Optional<HabitCompletion> existing =
                completionRepository.findByHabitIdAndCompletedDate(habitId, today);

        if (existing.isPresent()) {
            HabitCompletion completion = existing.get();
            completion.setStatus(HabitCompletion.Status.FAILED);
            completion.setNotes(notes);
            completionRepository.save(completion);
        } else {
            Habit habit = habitRepository.findById(habitId)
                    .orElseThrow(() -> new RuntimeException("Habit not found"));

            HabitCompletion completion = HabitCompletion.builder()
                    .habit(habit)
                    .completedDate(today)
                    .status(HabitCompletion.Status.FAILED)
                    .notes(notes)
                    .build();

            completionRepository.save(completion);
        }

        // No Kafka event for failed — streak stays as is
    }

    // ─── HISTORY ──────────────────────────────────────────────

    public List<HabitCompletionDTO> getLast30Days(Long habitId) {
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(29);
        return completionRepository
                .findByHabitIdAndCompletedDateBetween(habitId, start, end)
                .stream()
                .map(HabitCompletionDTO::fromEntity)  // ← convert to DTO
                .collect(java.util.stream.Collectors.toList());
    }

    // ─── STREAK ───────────────────────────────────────────────

    public Streak getStreak(Long habitId) {

        // 1. Check Redis cache first
        Streak cached = redisCacheService.getCachedStreak(habitId);
        if (cached != null) {
            return cached;   // ← return instantly from cache!
        }

        // 2. Cache miss → get from MySQL
        Streak streak = streakRepository.findByHabitId(habitId)
                .orElseThrow(() -> new RuntimeException("Streak not found"));

        // 3. Store in Redis for next time
        redisCacheService.cacheStreak(habitId, streak);

        return streak;
    }
}