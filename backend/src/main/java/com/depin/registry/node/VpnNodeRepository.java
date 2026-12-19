package com.depin.registry.node;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VpnNodeRepository extends JpaRepository<VpnNode, Long> {
    List<VpnNode> findByStatus(VpnNode.Status status);
    List<VpnNode> findByRegion(String region);
    List<VpnNode> findByOwnerWallet(String ownerWallet);
    List<VpnNode> findByStatusOrderByReputationScoreDesc(VpnNode.Status status);
}
