package com.depin.registry.node;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Immutable, signed telemetry report from a node. Kept as an audit log so
 * reputation inputs are independently re-verifiable — the same property a
 * blockchain gives you, implemented here with signed payloads.
 */
@Entity
@Table(name = "heartbeats", indexes = {
        @Index(name = "idx_hb_node_time", columnList = "nodeId,receivedAt")
})
public class Heartbeat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long nodeId;

    @Column(nullable = false)
    private Instant receivedAt = Instant.now();

    /** Node-local timestamp the payload claims — used for clock-skew checks. */
    private Instant nodeTimestamp;

    private double latencyMs;
    private double bandwidthMbps;
    private long bytesServedSinceLast;
    private int activePeers;

    /** Ed25519 signature over the canonical payload, hex-encoded. */
    @Column(length = 128, nullable = false)
    private String signature;

    /** Monotonic per-node sequence number — prevents replay/reorder. */
    @Column(nullable = false)
    private long sequence;

    public Long getId() { return id; }
    public Long getNodeId() { return nodeId; }
    public void setNodeId(Long nodeId) { this.nodeId = nodeId; }
    public Instant getReceivedAt() { return receivedAt; }
    public Instant getNodeTimestamp() { return nodeTimestamp; }
    public void setNodeTimestamp(Instant nodeTimestamp) { this.nodeTimestamp = nodeTimestamp; }
    public double getLatencyMs() { return latencyMs; }
    public void setLatencyMs(double latencyMs) { this.latencyMs = latencyMs; }
    public double getBandwidthMbps() { return bandwidthMbps; }
    public void setBandwidthMbps(double bandwidthMbps) { this.bandwidthMbps = bandwidthMbps; }
    public long getBytesServedSinceLast() { return bytesServedSinceLast; }
    public void setBytesServedSinceLast(long bytesServedSinceLast) { this.bytesServedSinceLast = bytesServedSinceLast; }
    public int getActivePeers() { return activePeers; }
    public void setActivePeers(int activePeers) { this.activePeers = activePeers; }
    public String getSignature() { return signature; }
    public void setSignature(String signature) { this.signature = signature; }
    public long getSequence() { return sequence; }
    public void setSequence(long sequence) { this.sequence = sequence; }
}
