package com.depin.registry.reputation;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reputation")
public class ReputationController {

    private final ScoreSnapshotRepository snapshotRepository;
    private final MerkleAnchorRepository anchorRepository;

    public ReputationController(ScoreSnapshotRepository snapshotRepository,
                                MerkleAnchorRepository anchorRepository) {
        this.snapshotRepository = snapshotRepository;
        this.anchorRepository = anchorRepository;
    }

    /** Score history for one node — feeds the reputation chart in the UI. */
    @GetMapping("/nodes/{nodeId}/history")
    public List<ScoreSnapshot> history(@PathVariable Long nodeId) {
        return snapshotRepository.findByNodeIdOrderByComputedAtDesc(nodeId);
    }

    /** Latest Merkle anchor — the value that would be anchored on-chain. */
    @GetMapping("/anchors/latest")
    public Object latestAnchor() {
        return anchorRepository.findTopByOrderByWindowEndDesc()
                .map(a -> Map.of(
                        "merkleRoot", a.getMerkleRoot(),
                        "windowStart", a.getWindowStart().toString(),
                        "windowEnd", a.getWindowEnd().toString(),
                        "leafCount", a.getLeafCount()))
                .orElse(Map.of("status", "no anchors yet"));
    }

    @GetMapping("/anchors")
    public List<MerkleAnchor> anchors() {
        return anchorRepository.findAll();
    }
}
