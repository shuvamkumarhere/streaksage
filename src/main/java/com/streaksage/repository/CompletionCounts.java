package com.streaksage.repository;

/** Projection for the single-pass completion counter query. */
public interface CompletionCounts {

    Number getTotal();

    Number getLast7();

    Number getLast30();
}
