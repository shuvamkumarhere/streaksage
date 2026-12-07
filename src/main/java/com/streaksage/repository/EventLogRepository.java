package com.streaksage.repository;

import com.streaksage.entity.EventLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface EventLogRepository extends JpaRepository<EventLog, Long> {

    boolean existsByEventId(String eventId);

    @Modifying
    @Query(value = "DELETE FROM event_log WHERE occurred_at < :cutoff LIMIT :limit", nativeQuery = true)
    int deleteOlderThan(@Param("cutoff") Instant cutoff, @Param("limit") int limit);
}
