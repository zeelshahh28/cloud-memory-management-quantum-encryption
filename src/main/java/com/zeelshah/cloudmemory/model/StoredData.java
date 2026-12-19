package com.zeelshah.cloudmemory.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Lob;

import java.time.Instant;

/** The encrypted content of a block together with the ML-DSA signature over it. */
@Embeddable
public record StoredData(
        @Lob @Column(name = "data_kem_ciphertext") byte[] kemCiphertext,
        @Column(name = "data_iv") byte[] iv,
        @Lob @Column(name = "data_ciphertext") byte[] ciphertext,
        @Lob @Column(name = "data_signature") byte[] signature,
        @Column(name = "data_stored_at") Instant storedAt) {
}
