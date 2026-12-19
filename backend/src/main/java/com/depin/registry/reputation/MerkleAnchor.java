package com.depin.registry.reputation;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * Periodic Merkle root over all score snapshots in a window. In production this
 * root is anchored on-chain (one cheap transaction); anyone can then verify a
 * given score with a Merkle proof without trusting the registry operator.
 */
@Entity
@Table(name = "merkle_anchors")
public class MerkleAnchor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 64)
    private String merkleRoot;

    @Column(nullable = false)
    private Instant windowStart;

    @Column(nullable = false)
    private Instant windowEnd;

    @Column(nullable = false)
    private int leafCount;

    @Column(columnDefinition = "TEXT")
    private String leavesJson;

    /** Null until the root is submitted to a chain. Holds the tx hash afterwards. */
    private String chainTxHash;

    public Long getId() { return id; }
    public String getMerkleRoot() { return merkleRoot; }
    public void setMerkleRoot(String merkleRoot) { this.merkleRoot = merkleRoot; }
    public Instant getWindowStart() { return windowStart; }
    public void setWindowStart(Instant windowStart) { this.windowStart = windowStart; }
    public Instant getWindowEnd() { return windowEnd; }
    public void setWindowEnd(Instant windowEnd) { this.windowEnd = windowEnd; }
    public int getLeafCount() { return leafCount; }
    public void setLeafCount(int leafCount) { this.leafCount = leafCount; }
    public String getLeavesJson() { return leavesJson; }
    public void setLeavesJson(String leavesJson) { this.leavesJson = leavesJson; }
    public String getChainTxHash() { return chainTxHash; }
    public void setChainTxHash(String chainTxHash) { this.chainTxHash = chainTxHash; }
}
