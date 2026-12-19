package com.depin.registry.auth;

import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final NonceService nonceService;
    private final JwtService jwtService;

    public AuthController(NonceService nonceService, JwtService jwtService) {
        this.nonceService = nonceService;
        this.jwtService = jwtService;
    }

    public record NonceRequest(@NotBlank String publicKey) {}
    public record VerifyRequest(@NotBlank String publicKey, @NotBlank String signature) {}

    /** Step 1: wallet requests a challenge to sign. */
    @PostMapping("/nonce")
    public Map<String, String> nonce(@RequestBody NonceRequest request) {
        String message = nonceService.issueChallenge(request.publicKey());
        return Map.of("message", message);
    }

    /** Step 2: wallet returns the Ed25519 signature; server verifies and issues a JWT. */
    @PostMapping("/verify")
    public ResponseEntity<?> verify(@RequestBody VerifyRequest request) {
        String expectedMessage = nonceService.consume(request.publicKey());
        if (expectedMessage == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "No valid challenge — request a nonce first"));
        }
        String key = normalizeKey(request.publicKey());
        boolean valid = SignatureVerifier.verifyEd25519(key, expectedMessage, request.signature());
        if (!valid) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("error", "Invalid signature"));
        }
        String wallet = SignatureVerifier.walletAddressFromPublicKey(key);
        String token = jwtService.issueToken(wallet, key);
        return ResponseEntity.ok(Map.of(
                "token", token,
                "walletAddress", wallet
        ));
    }

    private String normalizeKey(String key) {
        return key.toLowerCase().replaceFirst("^0x", "");
    }
}
