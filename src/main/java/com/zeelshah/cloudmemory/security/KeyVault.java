package com.zeelshah.cloudmemory.security;

import com.zeelshah.cloudmemory.exception.CryptoOperationException;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Protects private keys while they sit in the database. Each private key is encrypted with
 * AES-256-GCM under one master key that is supplied from outside the code (an environment variable).
 * Without the master key, a copy of the database is not enough to use the stored keys.
 */
public class KeyVault {

    private static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private final SecretKeySpec masterKey;
    private final SecureRandom random = new SecureRandom();

    public KeyVault(byte[] masterKeyBytes) {
        if (masterKeyBytes == null || masterKeyBytes.length != 32) {
            throw new CryptoOperationException("The master key must be exactly 32 bytes (256 bits)");
        }
        this.masterKey = new SecretKeySpec(masterKeyBytes, "AES");
    }

    /** Returns the random IV followed by the encrypted key and its authentication tag. */
    public byte[] wrap(byte[] privateKeyBytes) {
        try {
            byte[] iv = new byte[GCM_IV_BYTES];
            random.nextBytes(iv);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            byte[] encrypted = cipher.doFinal(privateKeyBytes);

            byte[] wrapped = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, wrapped, 0, iv.length);
            System.arraycopy(encrypted, 0, wrapped, iv.length, encrypted.length);
            return wrapped;
        } catch (GeneralSecurityException e) {
            throw new CryptoOperationException("Could not wrap the key", e);
        }
    }

    public byte[] unwrap(byte[] wrapped) {
        try {
            byte[] iv = Arrays.copyOfRange(wrapped, 0, GCM_IV_BYTES);
            byte[] encrypted = Arrays.copyOfRange(wrapped, GCM_IV_BYTES, wrapped.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_BITS, iv));
            return cipher.doFinal(encrypted);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new CryptoOperationException("Could not unwrap the key: wrong master key or damaged data", e);
        }
    }
}
