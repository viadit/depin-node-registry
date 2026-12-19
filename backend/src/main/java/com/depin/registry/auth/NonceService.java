package com.depin.registry.auth;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Issues single-use, time-boxed login challenges so a captured signature
 * cannot be replayed. Each nonce expires after 5 minutes and is consumed
 * on successful verification.
 */
@Service
public class NonceService {

    private static final long TTL_SECONDS = 300;

    private record Challenge(String message, Instant expiresAt) {}

    private final Map<String, Challenge> challenges = new ConcurrentHashMap<>();

    public String issueChallenge(String publicKeyHex) {
        String nonce = UUID.randomUUID().toString();
        String message = "DePIN Node Registry login\nnonce: " + nonce;
        challenges.put(normalize(publicKeyHex), new Challenge(message, Instant.now().plusSeconds(TTL_SECONDS)));
        return message;
    }

    /**
     * Validates and consumes the challenge for a key. Returns the message that
     * should have been signed, or null if there is no valid outstanding challenge.
     */
    public String consume(String publicKeyHex) {
        Challenge challenge = challenges.remove(normalize(publicKeyHex));
        if (challenge == null || Instant.now().isAfter(challenge.expiresAt())) {
            return null;
        }
        return challenge.message();
    }

    private String normalize(String key) {
        return key == null ? "" : key.toLowerCase().replaceFirst("^0x", "");
    }
}
