package com.zeelshah.cloudmemory.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Lob;

/**
 * The two key pairs that protect one memory block. Public keys are stored as they are.
 * Private keys are stored only after being encrypted by the KeyVault.
 */
@Embeddable
public record KeyMaterial(
        @Lob @Column(name = "kem_public_key") byte[] kemPublicKey,
        @Lob @Column(name = "kem_private_key_wrapped") byte[] wrappedKemPrivateKey,
        @Lob @Column(name = "signing_public_key") byte[] signingPublicKey,
        @Lob @Column(name = "signing_private_key_wrapped") byte[] wrappedSigningPrivateKey) {
}
