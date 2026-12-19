package com.zeelshah.cloudmemory.security;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/**
 * Everything needed to decrypt one piece of data, except the private key.
 *
 * @param kemCiphertext output of ML-KEM encapsulation; only the private key holder can turn it back into the AES key
 * @param iv            random 12-byte nonce used by AES-GCM
 * @param ciphertext    the encrypted data followed by the 16-byte GCM authentication tag
 */
public record EncryptedPayload(byte[] kemCiphertext, byte[] iv, byte[] ciphertext) {

    /**
     * Builds the exact byte string that is signed. Each part is prefixed with its length so that
     * moving bytes from one part to another changes the signed value.
     */
    public byte[] bytesToSign(byte[] context) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] part : new byte[][]{context, kemCiphertext, iv, ciphertext}) {
            out.writeBytes(ByteBuffer.allocate(4).putInt(part.length).array());
            out.writeBytes(part);
        }
        return out.toByteArray();
    }
}
