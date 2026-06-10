package com.streaksage.controller;

import com.streaksage.dto.HabitCompletionDTO;
import com.streaksage.dto.HabitDTO;
import com.streaksage.model.Habit;
import com.streaksage.model.Streak;
import com.streaksage.service.HabitService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/habits")
@CrossOrigin(origins = "http://localhost:5173")
public class HabitController {

    @Autowired
    private HabitService habitService;

    // ─── HABIT CRUD ───────────────────────────────────────────

    @GetMapping
    public ResponseEntity<List<HabitDTO>> getAllHabits() {
        return ResponseEntity.ok(habitService.getAllHabits());
    }


    @PostMapping
    public ResponseEntity<HabitDTO> createHabit(@RequestBody Habit habit) {
        return ResponseEntity.ok(habitService.createHabit(habit));
    }

    @PutMapping("/{id}")
    public ResponseEntity<HabitDTO> updateHabit(
            @PathVariable Long id,
            @RequestBody Habit habit) {
        return ResponseEntity.ok(habitService.updateHabit(id, habit));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteHabit(@PathVariable Long id) {
        habitService.deleteHabit(id);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{id}/archive")
    public ResponseEntity<Habit> archiveHabit(@PathVariable Long id) {
        return ResponseEntity.ok(habitService.archiveHabit(id));
    }

    // ─── COMPLETIONS ──────────────────────────────────────────

    // Request body for completion
    public static class CompletionRequest {
        private String notes;
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
    }

    @PostMapping("/{id}/complete")
    public ResponseEntity<Void> markComplete(
            @PathVariable Long id,
            @RequestBody(required = false) CompletionRequest request) {
        String notes = request != null ? request.getNotes() : null;
        habitService.markComplete(id, notes);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/skip")
    public ResponseEntity<Void> markSkipped(
            @PathVariable Long id,
            @RequestBody(required = false) CompletionRequest request) {
        String notes = request != null ? request.getNotes() : null;
        habitService.markSkipped(id, notes);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{id}/fail")
    public ResponseEntity<Void> markFailed(
            @PathVariable Long id,
            @RequestBody(required = false) CompletionRequest request) {
        String notes = request != null ? request.getNotes() : null;
        habitService.markFailed(id, notes);
        return ResponseEntity.ok().build();
    }

    // ─── HISTORY ──────────────────────────────────────────────

    @GetMapping("/{id}/history")
    public ResponseEntity<List<HabitCompletionDTO>> getHistory(@PathVariable Long id) {
        return ResponseEntity.ok(habitService.getLast30Days(id));
    }

    // ─── STREAK ───────────────────────────────────────────────

    @GetMapping("/{id}/streak")
    public ResponseEntity<Streak> getStreak(@PathVariable Long id) {
        return ResponseEntity.ok(habitService.getStreak(id));
    }
}