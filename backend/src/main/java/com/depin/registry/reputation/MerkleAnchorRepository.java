package com.depin.registry.reputation;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MerkleAnchorRepository extends JpaRepository<MerkleAnchor, Long> {
    Optional<MerkleAnchor> findTopByOrderByWindowEndDesc();
}
