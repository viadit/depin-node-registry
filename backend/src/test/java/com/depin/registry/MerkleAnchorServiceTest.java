package com.depin.registry;

import com.depin.registry.reputation.MerkleAnchorService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MerkleAnchorServiceTest {

    @Test
    void singleLeafIsItsOwnRoot() {
        String leaf = MerkleAnchorService.leafHash(1, 90.5, 1000L);
        assertEquals(leaf, MerkleAnchorService.merkleRoot(new ArrayList<>(List.of(leaf))));
    }

    @Test
    void rootChangesWithLeafContent() {
        List<String> leavesA = new ArrayList<>(List.of(
                MerkleAnchorService.leafHash(1, 90.0, 1000L),
                MerkleAnchorService.leafHash(2, 80.0, 1000L)));
        List<String> leavesB = new ArrayList<>(List.of(
                MerkleAnchorService.leafHash(1, 91.0, 1000L),
                MerkleAnchorService.leafHash(2, 80.0, 1000L)));
        assertNotEquals(MerkleAnchorService.merkleRoot(leavesA), MerkleAnchorService.merkleRoot(leavesB));
    }

    @Test
    void handlesOddLeafCount() {
        List<String> leaves = new ArrayList<>(List.of(
                MerkleAnchorService.leafHash(1, 90.0, 1000L),
                MerkleAnchorService.leafHash(2, 80.0, 1000L),
                MerkleAnchorService.leafHash(3, 70.0, 1000L)));
        String root = MerkleAnchorService.merkleRoot(leaves);
        assertEquals(64, root.length());
    }

    @Test
    void deterministicForSameInput() {
        List<String> leaves = new ArrayList<>(List.of(
                MerkleAnchorService.leafHash(1, 90.0, 1000L),
                MerkleAnchorService.leafHash(2, 80.0, 1000L)));
        assertEquals(MerkleAnchorService.merkleRoot(leaves),
                MerkleAnchorService.merkleRoot(new ArrayList<>(leaves)));
    }
}
