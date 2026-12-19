package com.depin.registry.node;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "vpn_nodes", indexes = {
        @Index(name = "idx_nodes_wallet", columnList = "ownerWallet"),
        @Index(name = "idx_nodes_status", columnList = "status"),
        @Index(name = "idx_nodes_region", columnList = "region")
})
public class VpnNode {

    public enum Status { PENDING, ACTIVE, DEGRADED, OFFLINE, RETIRED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Wallet address of the node operator — the on-chain identity. */
    @Column(nullable = false)
    private String ownerWallet;

    /** Ed25519 public key the node uses to sign heartbeats (hex). */
    @Column(nullable = false, length = 64)
    private String nodePublicKey;

    @Column(nullable = false)
    private String wireguardEndpoint;   // host:port peers connect to

    @Column(nullable = false)
    private String region;              // e.g. "ap-south-1"

    private String isp;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.PENDING;

    // Rolling metrics, updated from signed heartbeats
    private double uptimePercent30d;
    private double avgLatencyMs;
    private double avgBandwidthMbps;
    private long totalBytesServed;
    private int activePeers;

    private double reputationScore;

    @Column(nullable = false)
    private Instant registeredAt = Instant.now();

    private Instant lastHeartbeatAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getOwnerWallet() { return ownerWallet; }
    public void setOwnerWallet(String ownerWallet) { this.ownerWallet = ownerWallet; }
    public String getNodePublicKey() { return nodePublicKey; }
    public void setNodePublicKey(String nodePublicKey) { this.nodePublicKey = nodePublicKey; }
    public String getWireguardEndpoint() { return wireguardEndpoint; }
    public void setWireguardEndpoint(String wireguardEndpoint) { this.wireguardEndpoint = wireguardEndpoint; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public String getIsp() { return isp; }
    public void setIsp(String isp) { this.isp = isp; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public double getUptimePercent30d() { return uptimePercent30d; }
    public void setUptimePercent30d(double uptimePercent30d) { this.uptimePercent30d = uptimePercent30d; }
    public double getAvgLatencyMs() { return avgLatencyMs; }
    public void setAvgLatencyMs(double avgLatencyMs) { this.avgLatencyMs = avgLatencyMs; }
    public double getAvgBandwidthMbps() { return avgBandwidthMbps; }
    public void setAvgBandwidthMbps(double avgBandwidthMbps) { this.avgBandwidthMbps = avgBandwidthMbps; }
    public long getTotalBytesServed() { return totalBytesServed; }
    public void setTotalBytesServed(long totalBytesServed) { this.totalBytesServed = totalBytesServed; }
    public int getActivePeers() { return activePeers; }
    public void setActivePeers(int activePeers) { this.activePeers = activePeers; }
    public double getReputationScore() { return reputationScore; }
    public void setReputationScore(double reputationScore) { this.reputationScore = reputationScore; }
    public Instant getRegisteredAt() { return registeredAt; }
    public void setRegisteredAt(Instant registeredAt) { this.registeredAt = registeredAt; }
    public Instant getLastHeartbeatAt() { return lastHeartbeatAt; }
    public void setLastHeartbeatAt(Instant lastHeartbeatAt) { this.lastHeartbeatAt = lastHeartbeatAt; }
}
