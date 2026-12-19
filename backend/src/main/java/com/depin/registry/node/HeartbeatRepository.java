package com.depin.registry.node;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;

public interface HeartbeatRepository extends JpaRepository<Heartbeat, Long> {

    Optional<Heartbeat> findTopByNodeIdOrderBySequenceDesc(Long nodeId);

    long countByNodeIdAndReceivedAtAfter(Long nodeId, Instant since);

    @Query("select avg(h.latencyMs) from Heartbeat h where h.nodeId = :nodeId and h.receivedAt > :since")
    Double avgLatencySince(Long nodeId, Instant since);

    @Query("select avg(h.bandwidthMbps) from Heartbeat h where h.nodeId = :nodeId and h.receivedAt > :since")
    Double avgBandwidthSince(Long nodeId, Instant since);
}
