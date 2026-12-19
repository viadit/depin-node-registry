package com.depin.registry.reputation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface ScoreSnapshotRepository extends JpaRepository<ScoreSnapshot, Long> {
    List<ScoreSnapshot> findByComputedAtAfterOrderByComputedAtAsc(Instant since);
    List<ScoreSnapshot> findByNodeIdOrderByComputedAtDesc(Long nodeId);
}
