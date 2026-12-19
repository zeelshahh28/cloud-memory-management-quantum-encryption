package com.zeelshah.cloudmemory;

import com.zeelshah.cloudmemory.exception.CryptoOperationException;
import com.zeelshah.cloudmemory.security.EncryptedPayload;
import com.zeelshah.cloudmemory.security.KeyVault;
import com.zeelshah.cloudmemory.security.PostQuantumCrypto;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PostQuantumCryptoTest {

    private static final PostQuantumCrypto crypto = new PostQuantumCrypto();
    private static KeyPair kemKeys;
    private static KeyPair signingKeys;

    private final byte[] context = "block-1".getBytes(StandardCharsets.UTF_8);
    private final byte[] message = "secret report".getBytes(StandardCharsets.UTF_8);

    @BeforeAll
    static void generateKeys() {
        kemKeys = crypto.generateKemKeyPair();
        signingKeys = crypto.generateSignatureKeyPair();
    }

    @Test
    void encryptedDataCanBeDecryptedWithThePrivateKey() {
        EncryptedPayload payload = crypto.encrypt(message, kemKeys.getPublic(), context);

        byte[] decrypted = crypto.decrypt(payload, kemKeys.getPrivate(), context);

        assertArrayEquals(message, decrypted);
        assertFalse(Arrays.equals(message, payload.ciphertext()));
    }

    @Test
    void realMlKem768AndMlDsa65ObjectsAreUsed() {
        EncryptedPayload payload = crypto.encrypt(message, kemKeys.getPublic(), context);
        byte[] signature = crypto.sign(payload.bytesToSign(context), signingKeys.getPrivate());

        // Sizes defined by the standards: ML-KEM-768 ciphertext 1088 bytes, ML-DSA-65 signature 3309 bytes
        assertEquals(1088, payload.kemCiphertext().length);
        assertEquals(3309, signature.length);
        assertEquals(12, payload.iv().length);
        assertEquals(message.length + 16, payload.ciphertext().length);
    }

    @Test
    void encryptingTheSameDataTwiceGivesDifferentResults() {
        EncryptedPayload first = crypto.encrypt(message, kemKeys.getPublic(), context);
        EncryptedPayload second = crypto.encrypt(message, kemKeys.getPublic(), context);

        assertFalse(Arrays.equals(first.ciphertext(), second.ciphertext()));
        assertFalse(Arrays.equals(first.kemCiphertext(), second.kemCiphertext()));
    }

    @Test
    void decryptionWithAnotherPrivateKeyFails() {
        EncryptedPayload payload = crypto.encrypt(message, kemKeys.getPublic(), context);
        KeyPair otherKeys = crypto.generateKemKeyPair();

        assertThrows(CryptoOperationException.class,
                () -> crypto.decrypt(payload, otherKeys.getPrivate(), context));
    }

    @Test
    void modifiedCiphertextIsDetected() {
        EncryptedPayload payload = crypto.encrypt(message, kemKeys.getPublic(), context);
        byte[] damaged = payload.ciphertext().clone();
        damaged[0] ^= 1;
        EncryptedPayload tampered = new EncryptedPayload(payload.kemCiphertext(), payload.iv(), damaged);

        assertThrows(CryptoOperationException.class,
                () -> crypto.decrypt(tampered, kemKeys.getPrivate(), context));
    }

    @Test
    void ciphertextCannotBeMovedToAnotherBlock() {
        EncryptedPayload payload = crypto.encrypt(message, kemKeys.getPublic(), context);
        byte[] otherContext = "block-2".getBytes(StandardCharsets.UTF_8);

        assertThrows(CryptoOperationException.class,
                () -> crypto.decrypt(payload, kemKeys.getPrivate(), otherContext));
    }

    @Test
    void validSignatureVerifiesAndAnyChangeBreaksIt() {
        EncryptedPayload payload = crypto.encrypt(message, kemKeys.getPublic(), context);
        byte[] signed = payload.bytesToSign(context);
        byte[] signature = crypto.sign(signed, signingKeys.getPrivate());

        assertTrue(crypto.verify(signed, signature, signingKeys.getPublic()));

        byte[] changed = signed.clone();
        changed[changed.length - 1] ^= 1;
        assertFalse(crypto.verify(changed, signature, signingKeys.getPublic()));
    }

    @Test
    void signatureFromAnotherKeyIsRejected() {
        byte[] signature = crypto.sign(message, crypto.generateSignatureKeyPair().getPrivate());

        assertFalse(crypto.verify(message, signature, signingKeys.getPublic()));
    }

    @Test
    void keysSurviveEncodingAndRestoring() {
        byte[] publicBytes = kemKeys.getPublic().getEncoded();
        byte[] privateBytes = kemKeys.getPrivate().getEncoded();
        EncryptedPayload payload = crypto.encrypt(message,
                crypto.publicKeyFromBytes(publicBytes, PostQuantumCrypto.kemAlgorithm()), context);

        byte[] decrypted = crypto.decrypt(payload,
                crypto.privateKeyFromBytes(privateBytes, PostQuantumCrypto.kemAlgorithm()), context);

        assertArrayEquals(message, decrypted);
    }

    @Test
    void keyVaultWrapsAndUnwrapsAPrivateKey() {
        KeyVault vault = new KeyVault(randomMasterKey());
        byte[] privateBytes = kemKeys.getPrivate().getEncoded();

        byte[] wrapped = vault.wrap(privateBytes);

        assertNotEquals(privateBytes.length, 0);
        assertFalse(Arrays.equals(privateBytes, wrapped));
        assertArrayEquals(privateBytes, vault.unwrap(wrapped));
    }

    @Test
    void keyVaultRejectsTheWrongMasterKeyAndDamagedData() {
        KeyVault vault = new KeyVault(randomMasterKey());
        byte[] wrapped = vault.wrap(kemKeys.getPrivate().getEncoded());

        assertThrows(CryptoOperationException.class, () -> new KeyVault(randomMasterKey()).unwrap(wrapped));
        wrapped[20] ^= 1;
        assertThrows(CryptoOperationException.class, () -> vault.unwrap(wrapped));
    }

    @Test
    void keyVaultRequiresA256BitMasterKey() {
        assertThrows(CryptoOperationException.class, () -> new KeyVault(new byte[16]));
        assertThrows(CryptoOperationException.class, () -> new KeyVault(null));
    }

    private byte[] randomMasterKey() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return key;
    }
}
