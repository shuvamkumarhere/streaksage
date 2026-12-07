package com.streaksage.service;

import com.streaksage.dto.StreakSnapshot;
import com.streaksage.entity.Habit;
import com.streaksage.entity.Streak;
import com.streaksage.entity.User;
import com.streaksage.kafka.event.HabitEvent;
import com.streaksage.kafka.event.HabitEventType;
import com.streaksage.repository.HabitCompletionRepository;
import com.streaksage.repository.HabitRepository;
import com.streaksage.repository.StreakRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Date;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

class StreakServiceTest {

    private final StreakRepository streakRepo = mock(StreakRepository.class);
    private final HabitRepository habitRepo = mock(HabitRepository.class);
    private final HabitCompletionRepository completionRepo = mock(HabitCompletionRepository.class);
    private StreakService service;

    private static final LocalDate D = LocalDate.of(2026, 12, 7);

    @BeforeEach
    void setUp() {
        service = new StreakService(streakRepo, habitRepo, completionRepo, new MetricsService(new SimpleMeterRegistry()));
        User user = new User();
        user.setId(1L);
        user.setTimezone("Asia/Kolkata");
        Habit habit = new Habit();
        habit.setId(10L);
        habit.setUser(user);
        when(habitRepo.findById(10L)).thenReturn(Optional.of(habit));
        when(streakRepo.save(any(Streak.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void nextDayCompletionUsesIncrementalPath() {
        Streak existing = new Streak(10L, 1L);
        existing.setCurrentStreak(2);
        existing.setLongestStreak(2);
        existing.setStreakStartDate(D.minusDays(2));
        existing.setLastCompletedDate(D.minusDays(1));
        when(streakRepo.findById(10L)).thenReturn(Optional.of(existing));

        StreakSnapshot snap = service.apply(HabitEvent.of(HabitEventType.HABIT_COMPLETED, 1L, 10L, D));

        assertThat(snap.getCurrentStreak()).isEqualTo(3);
        assertThat(snap.getLongestStreak()).isEqualTo(3);
        assertThat(snap.getTimezone()).isEqualTo("Asia/Kolkata");
        verify(completionRepo, never()).findAllCompletionDates(anyLong());
    }

    @Test
    void undoRecomputesFromHistory() {
        Streak existing = new Streak(10L, 1L);
        existing.setCurrentStreak(3);
        existing.setLongestStreak(3);
        existing.setLastCompletedDate(D);
        when(streakRepo.findById(10L)).thenReturn(Optional.of(existing));
        // D-1 was undone: remaining history D-2, D
        when(completionRepo.findAllCompletionDates(10L))
                .thenReturn(Arrays.asList(Date.valueOf(D.minusDays(2)), Date.valueOf(D)));

        StreakSnapshot snap = service.apply(HabitEvent.of(HabitEventType.COMPLETION_UNDONE, 1L, 10L, D.minusDays(1)));

        assertThat(snap.getCurrentStreak()).isEqualTo(1);
        assertThat(snap.getLongestStreak()).isEqualTo(1);
        assertThat(snap.getLastCompletedDate()).isEqualTo(D);
    }
}
