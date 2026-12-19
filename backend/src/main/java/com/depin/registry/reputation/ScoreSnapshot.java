package com.depin.registry.reputation;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "score_snapshots", indexes = {
        @Index(name = "idx_snap_node", columnList = "nodeId,computedAt")
})
public class ScoreSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long nodeId;

    @Column(nullable = false)
    private double score;

    @Column(nullable = false)
    private Instant computedAt = Instant.now();

    public Long getId() { return id; }
    public Long getNodeId() { return nodeId; }
    public void setNodeId(Long nodeId) { this.nodeId = nodeId; }
    public double getScore() { return score; }
    public void setScore(double score) { this.score = score; }
    public Instant getComputedAt() { return computedAt; }
}
