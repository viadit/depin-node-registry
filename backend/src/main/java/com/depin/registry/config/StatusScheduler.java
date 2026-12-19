package com.depin.registry.config;

import com.depin.registry.node.NodeService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class StatusScheduler {

    private final NodeService nodeService;

    public StatusScheduler(NodeService nodeService) {
        this.nodeService = nodeService;
    }

    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void refreshNodeStatuses() {
        nodeService.refreshStatuses();
    }
}
