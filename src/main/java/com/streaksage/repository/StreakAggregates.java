package com.streaksage.repository;

/** Projection: per-user streak aggregates computed from the streaks table. */
public interface StreakAggregates {

    Number getBestStreak();

    Number getActiveStreaks();
}
