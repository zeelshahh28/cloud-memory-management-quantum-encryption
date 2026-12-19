package com.zeelshah.cloudmemory.security;

import com.zeelshah.cloudmemory.exception.CryptoOperationException;
import org.bouncycastle.jcajce.SecretKeyWithEncapsulation;
import org.bouncycastle.jcajce.spec.KEMExtractSpec;
import org.bouncycastle.jcajce.spec.KEMGenerateSpec;
import org.bouncycastle.jce.provider.BouncyCastleProvider;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Provider;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;

/**
 * The cryptographic primitives of the project. Three different tools are combined here,
 * and each one does a different job:
 * <ul>
 *   <li><b>ML-KEM-768</b> (FIPS 203) is a key encapsulation mechanism. It does not encrypt data.
 *       It lets two parties agree on a fresh 256-bit secret using mathematics that is believed to resist quantum attacks.</li>
 *   <li><b>AES-256-GCM</b> is the symmetric cipher that actually encrypts the data, using the secret from ML-KEM.
 *       GCM also adds an authentication tag, so any change to the ciphertext is detected.</li>
 *   <li><b>ML-DSA-65</b> (FIPS 204) is a digital signature scheme. It proves who produced the stored package
 *       and that it has not been altered.</li>
 * </ul>
 * All algorithms come from Bouncy Castle (version 1.87) or the JDK. Nothing is implemented from scratch.
 */
public class PostQuantumCrypto {

    private static final String KEM_ALGORITHM = "ML-KEM";
    private static final String KEM_PARAMETER_SET = "ML-KEM-768";
    private static final String SIGNATURE_ALGORITHM = "ML-DSA";
    private static final String SIGNATURE_PARAMETER_SET = "ML-DSA-65";
    private static final int AES_KEY_BITS = 256;
    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    // Since version 1.79 the standardized ML-KEM and ML-DSA live in the main Bouncy Castle provider.
    private final Provider provider = new BouncyCastleProvider();
    private final SecureRandom random = new SecureRandom();

    public KeyPair generateKemKeyPair() {
        return generateKeyPair(KEM_PARAMETER_SET);
    }

    public KeyPair generateSignatureKeyPair() {
        return generateKeyPair(SIGNATURE_PARAMETER_SET);
    }

    /**
     * Encrypts data for the owner of the ML-KEM public key.
     * The context (for example the block id) is authenticated but not encrypted, which binds the
     * ciphertext to the block it belongs to.
     */
    public EncryptedPayload encrypt(byte[] plaintext, PublicKey kemPublicKey, byte[] context) {
        try {
            KeyGenerator kem = KeyGenerator.getInstance(KEM_ALGORITHM, provider);
            kem.init(new KEMGenerateSpec(kemPublicKey, "AES", AES_KEY_BITS), random);
            SecretKeyWithEncapsulation sharedSecret = (SecretKeyWithEncapsulation) kem.generateKey();

            byte[] iv = new byte[GCM_IV_BYTES];
            random.nextBytes(iv);
            byte[] ciphertext = runAesGcm(Cipher.ENCRYPT_MODE, sharedSecret, iv, context, plaintext);
            return new EncryptedPayload(sharedSecret.getEncapsulation(), iv, ciphertext);
        } catch (GeneralSecurityException e) {
            throw new CryptoOperationException("Encryption failed", e);
        }
    }

    /** Recovers the AES key with the ML-KEM private key, then decrypts and authenticates the data. */
    public byte[] decrypt(EncryptedPayload payload, PrivateKey kemPrivateKey, byte[] context) {
        try {
            KeyGenerator kem = KeyGenerator.getInstance(KEM_ALGORITHM, provider);
            kem.init(new KEMExtractSpec(kemPrivateKey, payload.kemCiphertext(), "AES", AES_KEY_BITS), random);
            SecretKey sharedSecret = kem.generateKey();
            return runAesGcm(Cipher.DECRYPT_MODE, sharedSecret, payload.iv(), context, payload.ciphertext());
        } catch (GeneralSecurityException e) {
            // A wrong key or modified data both end up here: the GCM tag does not match.
            throw new CryptoOperationException("Decryption failed: wrong key or data was modified", e);
        }
    }

    public byte[] sign(byte[] message, PrivateKey signingKey) {
        try {
            Signature signature = Signature.getInstance(SIGNATURE_ALGORITHM, provider);
            signature.initSign(signingKey, random);
            signature.update(message);
            return signature.sign();
        } catch (GeneralSecurityException e) {
            throw new CryptoOperationException("Signing failed", e);
        }
    }

    /** Returns false for a bad signature instead of throwing, because that is a normal outcome of a check. */
    public boolean verify(byte[] message, byte[] signatureBytes, PublicKey verificationKey) {
        try {
            Signature signature = Signature.getInstance(SIGNATURE_ALGORITHM, provider);
            signature.initVerify(verificationKey);
            signature.update(message);
            return signature.verify(signatureBytes);
        } catch (GeneralSecurityException e) {
            return false;
        }
    }

    public PublicKey publicKeyFromBytes(byte[] encoded, String algorithm) {
        try {
            return KeyFactory.getInstance(algorithm, provider).generatePublic(new X509EncodedKeySpec(encoded));
        } catch (GeneralSecurityException e) {
            throw new CryptoOperationException("Invalid public key", e);
        }
    }

    public PrivateKey privateKeyFromBytes(byte[] encoded, String algorithm) {
        try {
            return KeyFactory.getInstance(algorithm, provider).generatePrivate(new PKCS8EncodedKeySpec(encoded));
        } catch (GeneralSecurityException e) {
            throw new CryptoOperationException("Invalid private key", e);
        }
    }

    public static String kemAlgorithm() {
        return KEM_ALGORITHM;
    }

    public static String signatureAlgorithm() {
        return SIGNATURE_ALGORITHM;
    }

    private KeyPair generateKeyPair(String parameterSet) {
        try {
            return KeyPairGenerator.getInstance(parameterSet, provider).generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new CryptoOperationException("Key generation failed", e);
        }
    }

    private byte[] runAesGcm(int mode, SecretKey key, byte[] iv, byte[] context, byte[] input)
            throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
        cipher.updateAAD(context);
        return cipher.doFinal(input);
    }
}
