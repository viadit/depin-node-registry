package com.depin.registry;

import com.depin.registry.auth.SignatureVerifier;
import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.*;

class SignatureVerifierTest {

    private static final HexFormat HEX = HexFormat.of();

    @Test
    void verifiesValidEd25519Signature() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("Ed25519");
        KeyPair keyPair = gen.generateKeyPair();

        // Extract the raw 32-byte public key from the X.509 encoding (last 32 bytes).
        byte[] x509 = keyPair.getPublic().getEncoded();
        byte[] rawPub = new byte[32];
        System.arraycopy(x509, x509.length - 32, rawPub, 0, 32);
        String pubHex = HEX.formatHex(rawPub);

        String message = "DePIN Node Registry login\nnonce: test-nonce-123";
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(keyPair.getPrivate());
        signer.update(message.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String sigHex = HEX.formatHex(signer.sign());

        assertTrue(SignatureVerifier.verifyEd25519(pubHex, message, sigHex));
    }

    @Test
    void rejectsTamperedMessage() throws Exception {
        KeyPairGenerator gen = KeyPairGenerator.getInstance("Ed25519");
        KeyPair keyPair = gen.generateKeyPair();
        byte[] x509 = keyPair.getPublic().getEncoded();
        byte[] rawPub = new byte[32];
        System.arraycopy(x509, x509.length - 32, rawPub, 0, 32);
        String pubHex = HEX.formatHex(rawPub);

        String message = "DePIN Node Registry login\nnonce: abc";
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(keyPair.getPrivate());
        signer.update(message.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String sigHex = HEX.formatHex(signer.sign());

        assertFalse(SignatureVerifier.verifyEd25519(pubHex, message + "-tampered", sigHex));
        assertFalse(SignatureVerifier.verifyEd25519(pubHex, message, "00".repeat(64)));
        assertFalse(SignatureVerifier.verifyEd25519("zz", message, sigHex));
    }

    @Test
    void derivesDeterministicWalletAddress() {
        String addr = SignatureVerifier.walletAddressFromPublicKey("a".repeat(64));
        assertTrue(addr.startsWith("0x"));
        assertEquals(42, addr.length());
        assertEquals(addr, SignatureVerifier.walletAddressFromPublicKey("a".repeat(64)));
    }
}
