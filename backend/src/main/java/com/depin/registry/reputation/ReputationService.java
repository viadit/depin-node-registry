package com.depin.registry.reputation;

import com.depin.registry.node.HeartbeatRepository;
import com.depin.registry.node.VpnNode;
import com.depin.registry.node.VpnNodeRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Recomputes node reputation scores on a fixed schedule.
 *
 * Score in [0, 100] = weighted sum of normalized components:
 *   uptime    — heartbeats received vs. expected over the trailing 24h (40%)
 *   latency   — 1 - clamp(avgLatency / 300ms) (25%)
 *   bandwidth — clamp(avgBandwidth / 1000 Mbps) (20%)
 *   longevity — clamp(node age / 90 days), rewards sustained operation (15%)
 *
 * Every input is derived from signed heartbeats, so scores are reproducible
 * and auditable. Snapshots are persisted for the Merkle anchoring job.
 */
@Service
public class ReputationService {

    private static final double EXPECTED_HEARTBEATS_PER_DAY = 288.0; // every 5 minutes

    private final VpnNodeRepository nodeRepository;
    private final HeartbeatRepository heartbeatRepository;
    private final ScoreSnapshotRepository snapshotRepository;

    private final double wUptime, wLatency, wBandwidth, wLongevity;

    public ReputationService(VpnNodeRepository nodeRepository,
                             HeartbeatRepository heartbeatRepository,
                             ScoreSnapshotRepository snapshotRepository,
                             @Value("${reputation.weights.uptime}") double wUptime,
                             @Value("${reputation.weights.latency}") double wLatency,
                             @Value("${reputation.weights.bandwidth}") double wBandwidth,
                             @Value("${reputation.weights.longevity}") double wLongevity) {
        this.nodeRepository = nodeRepository;
        this.heartbeatRepository = heartbeatRepository;
        this.snapshotRepository = snapshotRepository;
        this.wUptime = wUptime;
        this.wLatency = wLatency;
        this.wBandwidth = wBandwidth;
        this.wLongevity = wLongevity;
    }

    public double computeScore(VpnNode node) {
        Instant dayAgo = Instant.now().minus(24, ChronoUnit.HOURS);

        double uptime = clamp(heartbeatRepository.countByNodeIdAndReceivedAtAfter(node.getId(), dayAgo)
                / EXPECTED_HEARTBEATS_PER_DAY);

        Double avgLatency = heartbeatRepository.avgLatencySince(node.getId(), dayAgo);
        double latency = avgLatency == null ? 0 : clamp(1.0 - avgLatency / 300.0);

        Double avgBandwidth = heartbeatRepository.avgBandwidthSince(node.getId(), dayAgo);
        double bandwidth = avgBandwidth == null ? 0 : clamp(avgBandwidth / 1000.0);

        double longevity = clamp(Duration.between(node.getRegisteredAt(), Instant.now()).toDays() / 90.0);

        return round2(100.0 * (wUptime * uptime + wLatency * latency + wBandwidth * bandwidth + wLongevity * longevity));
    }

    @Scheduled(fixedDelayString = "${reputation.recompute-interval-ms}", initialDelay = 30000)
    @Transactional
    public void recomputeAll() {
        List<VpnNode> nodes = nodeRepository.findAll();
        for (VpnNode node : nodes) {
            if (node.getStatus() == VpnNode.Status.RETIRED) continue;
            double score = computeScore(node);
            node.setReputationScore(score);

            ScoreSnapshot snapshot = new ScoreSnapshot();
            snapshot.setNodeId(node.getId());
            snapshot.setScore(score);
            snapshotRepository.save(snapshot);
        }
        nodeRepository.flush();
    }

    private double clamp(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    private double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
