package com.depin.registry.reputation;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Builds a Merkle tree over the score snapshots produced since the last anchor
 * and persists the root. The root is what would be written on-chain; the leaves
 * are kept so inclusion proofs can be served. Anchoring turns "trust us" into
 * "verify it" — the core DePIN proposition.
 */
@Service
public class MerkleAnchorService {

    private static final HexFormat HEX = HexFormat.of();

    private final ScoreSnapshotRepository snapshotRepository;
    private final MerkleAnchorRepository anchorRepository;

    public MerkleAnchorService(ScoreSnapshotRepository snapshotRepository,
                               MerkleAnchorRepository anchorRepository) {
        this.snapshotRepository = snapshotRepository;
        this.anchorRepository = anchorRepository;
    }

    @Scheduled(fixedDelayString = "${reputation.anchor-interval-ms}", initialDelay = 60000)
    @Transactional
    public void anchorWindow() {
        Instant windowEnd = Instant.now();
        Instant windowStart = anchorRepository.findTopByOrderByWindowEndDesc()
                .map(MerkleAnchor::getWindowEnd)
                .orElse(windowEnd.minus(15, ChronoUnit.MINUTES));

        List<ScoreSnapshot> snapshots = snapshotRepository.findByComputedAtAfterOrderByComputedAtAsc(windowStart);
        if (snapshots.isEmpty()) return;

        List<String> leaves = snapshots.stream()
                .map(s -> leafHash(s.getNodeId(), s.getScore(), s.getComputedAt().toEpochMilli()))
                .toList();

        String root = merkleRoot(new ArrayList<>(leaves));

        MerkleAnchor anchor = new MerkleAnchor();
        anchor.setMerkleRoot(root);
        anchor.setWindowStart(windowStart);
        anchor.setWindowEnd(windowEnd);
        anchor.setLeafCount(leaves.size());
        anchor.setLeavesJson("[\"" + String.join("\",\"", leaves) + "\"]");
        anchorRepository.save(anchor);
    }

    public static String leafHash(long nodeId, double score, long epochMilli) {
        return sha256Hex(nodeId + ":" + score + ":" + epochMilli);
    }

    public static String merkleRoot(List<String> leaves) {
        if (leaves.isEmpty()) return "";
        while (leaves.size() > 1) {
            List<String> next = new ArrayList<>();
            for (int i = 0; i < leaves.size(); i += 2) {
                String left = leaves.get(i);
                String right = i + 1 < leaves.size() ? leaves.get(i + 1) : left; // duplicate odd leaf
                next.add(sha256Hex(left + right));
            }
            leaves = next;
        }
        return leaves.get(0);
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HEX.formatHex(digest.digest(input.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
