package com.streaksage.repository;

import com.streaksage.entity.Habit;
import com.streaksage.entity.HabitStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HabitRepository extends JpaRepository<Habit, Long> {

    Optional<Habit> findByIdAndUserId(Long id, Long userId);

    List<Habit> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<Habit> findByUserIdAndStatusOrderByCreatedAtDesc(Long userId, HabitStatus status);

    long countByUserId(Long userId);
}
