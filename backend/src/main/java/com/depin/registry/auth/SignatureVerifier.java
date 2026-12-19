package com.depin.registry.auth;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

/**
 * Verifies Ed25519 wallet signatures (Aptos/Solana-style).
 *
 * The wallet signs the UTF-8 bytes of a server-issued challenge message.
 * The public key is the raw 32-byte Ed25519 key, hex-encoded.
 * This mirrors how Aptos (`signMessage`) and Solana wallets authenticate:
 * possession of the private key is proven without it ever leaving the wallet.
 */
public final class SignatureVerifier {

    private static final HexFormat HEX = HexFormat.of();

    private SignatureVerifier() {}

    public static boolean verifyEd25519(String publicKeyHex, String message, String signatureHex) {
        try {
            byte[] pubKeyBytes = HEX.parseHex(publicKeyHex);
            byte[] signatureBytes = HEX.parseHex(signatureHex);
            if (pubKeyBytes.length != 32 || signatureBytes.length != 64) {
                return false;
            }

            // Wrap the raw 32-byte key into a SubjectPublicKeyInfo structure.
            // Ed25519 SPKI prefix (RFC 8410): 302a300506032b6570032100 + raw key
            byte[] spkiPrefix = HEX.parseHex("302a300506032b6570032100");
            byte[] spki = new byte[spkiPrefix.length + pubKeyBytes.length];
            System.arraycopy(spkiPrefix, 0, spki, 0, spkiPrefix.length);
            System.arraycopy(pubKeyBytes, 0, spki, spkiPrefix.length, pubKeyBytes.length);

            KeyFactory keyFactory = KeyFactory.getInstance("Ed25519");
            PublicKey publicKey = keyFactory.generatePublic(new X509EncodedKeySpec(spki));

            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(publicKey);
            verifier.update(message.getBytes(StandardCharsets.UTF_8));
            return verifier.verify(signatureBytes);
        } catch (Exception e) {
            return false;
        }
    }

    /** Derives the wallet address from a raw Ed25519 public key (hex, no 0x). */
    public static String walletAddressFromPublicKey(String publicKeyHex) {
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(HEX.parseHex(publicKeyHex));
            return "0x" + HEX.formatHex(digest).substring(0, 40);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid public key", e);
        }
    }
}
