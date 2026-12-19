package com.depin.registry.config;

import com.depin.registry.node.VpnNode;
import com.depin.registry.node.VpnNodeRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Random;

/**
 * Seeds demo nodes so a fresh deployment has a populated dashboard.
 * Disabled in the "prod" profile.
 */
@Component
@Profile("!prod | demo-seed")
public class DemoDataSeeder implements CommandLineRunner {

    private final VpnNodeRepository nodeRepository;

    public DemoDataSeeder(VpnNodeRepository nodeRepository) {
        this.nodeRepository = nodeRepository;
    }

    @Override
    public void run(String... args) {
        if (nodeRepository.count() > 0) return;
        Random random = new Random(42);
        String[][] samples = {
                {"vpn-in-01.example.net:51820", "ap-south-1", "Airtel"},
                {"vpn-in-02.example.net:51820", "ap-south-1", "Jio"},
                {"vpn-sg-01.example.net:51820", "ap-southeast-1", "Singtel"},
                {"vpn-de-01.example.net:51820", "eu-central-1", "Hetzner"},
                {"vpn-us-01.example.net:51820", "us-east-1", "DigitalOcean"},
                {"vpn-jp-01.example.net:51820", "ap-northeast-1", "Sakura"},
        };
        for (String[] s : samples) {
            VpnNode node = new VpnNode();
            node.setOwnerWallet("0x" + Long.toHexString(random.nextLong()).replace("-", "0"));
            node.setNodePublicKey(randomHex(random, 64));
            node.setWireguardEndpoint(s[0]);
            node.setRegion(s[1]);
            node.setIsp(s[2]);
            node.setStatus(VpnNode.Status.ACTIVE);
            node.setRegisteredAt(Instant.now().minus(random.nextInt(120) + 10, ChronoUnit.DAYS));
            node.setLastHeartbeatAt(Instant.now().minus(random.nextInt(4), ChronoUnit.MINUTES));
            node.setAvgLatencyMs(20 + random.nextDouble() * 180);
            node.setAvgBandwidthMbps(100 + random.nextDouble() * 800);
            node.setUptimePercent30d(95 + random.nextDouble() * 5);
            node.setTotalBytesServed(random.nextLong(500_000_000_000L));
            node.setActivePeers(random.nextInt(40));
            node.setReputationScore(40 + random.nextDouble() * 55);
            nodeRepository.save(node);
        }
    }

    private String randomHex(Random random, int len) {
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) sb.append("0123456789abcdef".charAt(random.nextInt(16)));
        return sb.toString();
    }
}
