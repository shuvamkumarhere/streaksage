package com.streaksage.repository;

import com.streaksage.model.Habit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface HabitRepository extends JpaRepository<Habit, Long> {
    List<Habit> findByDeletedAtIsNull();
    // That's it! Just by extending JpaRepository you get all these methods for free:
    // Method
    // findAll() Get all habits
    // findById(id)Get habit by id
    // save(habit)Create or update habit
    // deleteById(id)Delete habit by id
    // existsById(id)Check if habit exists
    // count()Count all habits
}