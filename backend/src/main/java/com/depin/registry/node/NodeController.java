package com.depin.registry.node;

import com.depin.registry.config.AuthInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/nodes")
public class NodeController {

    private final NodeService nodeService;

    public NodeController(NodeService nodeService) {
        this.nodeService = nodeService;
    }

    public record RegisterRequest(@NotBlank String nodePublicKey, @NotBlank String wireguardEndpoint,
                                  @NotBlank String region, String isp) {}

    public record HeartbeatRequest(double latencyMs, double bandwidthMbps, long bytesServedSinceLast,
                                   int activePeers, long sequence, long nodeTimestampEpochMs,
                                   @NotBlank String signature) {}

    @GetMapping
    public List<VpnNode> list(@RequestParam(required = false) String region,
                              @RequestParam(required = false) VpnNode.Status status) {
        return nodeService.listNodes(region, status);
    }

    @GetMapping("/{id}")
    public VpnNode get(@PathVariable Long id) {
        return nodeService.getNode(id);
    }

    @GetMapping("/leaderboard")
    public List<VpnNode> leaderboard() {
        return nodeService.listNodes(null, VpnNode.Status.ACTIVE);
    }

    @PostMapping("/register")
    public VpnNode register(@RequestBody RegisterRequest request, HttpServletRequest http) {
        String wallet = (String) http.getAttribute(AuthInterceptor.WALLET_ATTR);
        return nodeService.register(wallet, normalizeKey(request.nodePublicKey()),
                request.wireguardEndpoint(), request.region(), request.isp());
    }

    @PostMapping("/{id}/heartbeat")
    public Map<String, Object> heartbeat(@PathVariable Long id, @RequestBody HeartbeatRequest request) {
        Heartbeat hb = nodeService.ingestHeartbeat(id, request.latencyMs(), request.bandwidthMbps(),
                request.bytesServedSinceLast(), request.activePeers(), request.sequence(),
                request.nodeTimestampEpochMs(), request.signature());
        return Map.of("status", "accepted", "heartbeatId", hb.getId());
    }

    @PostMapping("/{id}/retire")
    public VpnNode retire(@PathVariable Long id, HttpServletRequest http) {
        String wallet = (String) http.getAttribute(AuthInterceptor.WALLET_ATTR);
        return nodeService.retire(id, wallet);
    }

    private String normalizeKey(String key) {
        return key.toLowerCase().replaceFirst("^0x", "");
    }
}
