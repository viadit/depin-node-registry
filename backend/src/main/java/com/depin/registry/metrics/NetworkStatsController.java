package com.depin.registry.metrics;

import com.depin.registry.node.VpnNode;
import com.depin.registry.node.VpnNodeRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/stats")
public class NetworkStatsController {

    private final VpnNodeRepository nodeRepository;

    public NetworkStatsController(VpnNodeRepository nodeRepository) {
        this.nodeRepository = nodeRepository;
    }

    /** Network-wide aggregate stats for the dashboard header. */
    @GetMapping("/network")
    public Map<String, Object> network() {
        var nodes = nodeRepository.findAll();
        Map<String, Object> stats = new HashMap<>();
        stats.put("totalNodes", nodes.size());
        stats.put("activeNodes", nodes.stream().filter(n -> n.getStatus() == VpnNode.Status.ACTIVE).count());
        stats.put("totalBytesServed", nodes.stream().mapToLong(VpnNode::getTotalBytesServed).sum());
        stats.put("totalPeers", nodes.stream().mapToInt(VpnNode::getActivePeers).sum());
        stats.put("regions", nodes.stream().map(VpnNode::getRegion).distinct().sorted().toList());
        stats.put("avgReputation", nodes.stream().mapToDouble(VpnNode::getReputationScore).average().orElse(0));
        return stats;
    }
}
