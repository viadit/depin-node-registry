package com.depin.registry.node;

import com.depin.registry.auth.SignatureVerifier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class NodeService {

    private final VpnNodeRepository nodeRepository;
    private final HeartbeatRepository heartbeatRepository;

    public NodeService(VpnNodeRepository nodeRepository, HeartbeatRepository heartbeatRepository) {
        this.nodeRepository = nodeRepository;
        this.heartbeatRepository = heartbeatRepository;
    }

    @Transactional
    public VpnNode register(String ownerWallet, String nodePublicKey, String endpoint, String region, String isp) {
        VpnNode node = new VpnNode();
        node.setOwnerWallet(ownerWallet);
        node.setNodePublicKey(nodePublicKey);
        node.setWireguardEndpoint(endpoint);
        node.setRegion(region);
        node.setIsp(isp);
        node.setStatus(VpnNode.Status.ACTIVE);
        return nodeRepository.save(node);
    }

    /**
     * Ingests a signed heartbeat. The payload format is canonical and signed by the
     * node's key, so the registry can prove it did not fabricate telemetry:
     *
     *   "heartbeat|{nodeId}|{sequence}|{nodeTimestampEpochMs}|{latencyMs}|{bandwidthMbps}|{bytesServed}|{activePeers}"
     */
    @Transactional
    public Heartbeat ingestHeartbeat(Long nodeId, double latencyMs, double bandwidthMbps,
                                     long bytesServed, int activePeers, long sequence,
                                     long nodeTimestampEpochMs, String signatureHex) {
        VpnNode node = nodeRepository.findById(nodeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Node not found"));

        if (node.getStatus() == VpnNode.Status.RETIRED) {
            throw new ResponseStatusException(HttpStatus.GONE, "Node is retired");
        }

        // Replay protection: sequence must strictly increase.
        long lastSeq = heartbeatRepository.findTopByNodeIdOrderBySequenceDesc(nodeId)
                .map(Heartbeat::getSequence).orElse(-1L);
        if (sequence <= lastSeq) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Stale or replayed heartbeat: sequence " + sequence + " <= " + lastSeq);
        }

        // Clock-skew guard: reject heartbeats timestamped far in past/future.
        Instant nodeTime = Instant.ofEpochMilli(nodeTimestampEpochMs);
        if (Math.abs(Duration.between(nodeTime, Instant.now()).toMinutes()) > 10) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Node clock skew exceeds 10 minutes");
        }

        String payload = canonicalPayload(nodeId, sequence, nodeTimestampEpochMs, latencyMs, bandwidthMbps, bytesServed, activePeers);
        if (!SignatureVerifier.verifyEd25519(node.getNodePublicKey(), payload, signatureHex)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Heartbeat signature invalid");
        }

        Heartbeat hb = new Heartbeat();
        hb.setNodeId(nodeId);
        hb.setSequence(sequence);
        hb.setNodeTimestamp(nodeTime);
        hb.setLatencyMs(latencyMs);
        hb.setBandwidthMbps(bandwidthMbps);
        hb.setBytesServedSinceLast(bytesServed);
        hb.setActivePeers(activePeers);
        hb.setSignature(signatureHex);
        heartbeatRepository.save(hb);

        // Update rolling aggregates with an exponential moving average (alpha = 0.3).
        node.setLastHeartbeatAt(Instant.now());
        node.setAvgLatencyMs(ema(node.getAvgLatencyMs(), latencyMs));
        node.setAvgBandwidthMbps(ema(node.getAvgBandwidthMbps(), bandwidthMbps));
        node.setTotalBytesServed(node.getTotalBytesServed() + bytesServed);
        node.setActivePeers(activePeers);
        if (node.getStatus() == VpnNode.Status.OFFLINE || node.getStatus() == VpnNode.Status.PENDING) {
            node.setStatus(VpnNode.Status.ACTIVE);
        }
        nodeRepository.save(node);
        return hb;
    }

    public static String canonicalPayload(long nodeId, long sequence, long tsEpochMs, double latencyMs,
                                          double bandwidthMbps, long bytesServed, int activePeers) {
        return "heartbeat|" + nodeId + "|" + sequence + "|" + tsEpochMs + "|"
                + latencyMs + "|" + bandwidthMbps + "|" + bytesServed + "|" + activePeers;
    }

    private double ema(double previous, double sample) {
        return previous == 0 ? sample : 0.7 * previous + 0.3 * sample;
    }

    /** Marks nodes OFFLINE if silent for over 15 minutes; DEGRADED if over 5. */
    @Transactional
    public void refreshStatuses() {
        Instant now = Instant.now();
        for (VpnNode node : nodeRepository.findAll()) {
            if (node.getStatus() == VpnNode.Status.RETIRED) continue;
            Instant last = node.getLastHeartbeatAt();
            if (last == null) {
                if (Duration.between(node.getRegisteredAt(), now).toMinutes() > 15) {
                    node.setStatus(VpnNode.Status.OFFLINE);
                }
                continue;
            }
            long silentMinutes = Duration.between(last, now).toMinutes();
            if (silentMinutes > 15) {
                node.setStatus(VpnNode.Status.OFFLINE);
            } else if (silentMinutes > 5 && node.getStatus() == VpnNode.Status.ACTIVE) {
                node.setStatus(VpnNode.Status.DEGRADED);
            }
        }
        nodeRepository.flush();
    }

    public List<VpnNode> listNodes(String region, VpnNode.Status status) {
        if (status != null) {
            return nodeRepository.findByStatusOrderByReputationScoreDesc(status);
        }
        if (region != null) {
            return nodeRepository.findByRegion(region);
        }
        return nodeRepository.findAll();
    }

    public VpnNode getNode(Long id) {
        return nodeRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Node not found"));
    }

    @Transactional
    public VpnNode retire(Long id, String wallet) {
        VpnNode node = getNode(id);
        if (!node.getOwnerWallet().equalsIgnoreCase(wallet)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the node owner can retire it");
        }
        node.setStatus(VpnNode.Status.RETIRED);
        return nodeRepository.save(node);
    }
}
