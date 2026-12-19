package com.zeelshah.cloudmemory.service;

import com.zeelshah.cloudmemory.cloud.CloudAllocation;
import com.zeelshah.cloudmemory.cloud.CloudMemoryPool;
import com.zeelshah.cloudmemory.exception.IntegrityVerificationException;
import com.zeelshah.cloudmemory.exception.InvalidRequestException;
import com.zeelshah.cloudmemory.exception.NodeUnavailableException;
import com.zeelshah.cloudmemory.exception.ResourceNotFoundException;
import com.zeelshah.cloudmemory.memory.AllocationStrategy;
import com.zeelshah.cloudmemory.model.AccessGrant;
import com.zeelshah.cloudmemory.model.AllocationStatus;
import com.zeelshah.cloudmemory.model.KeyMaterial;
import com.zeelshah.cloudmemory.model.MemoryAllocation;
import com.zeelshah.cloudmemory.model.SecurityOperation;
import com.zeelshah.cloudmemory.model.StoredData;
import com.zeelshah.cloudmemory.model.UserAccount;
import com.zeelshah.cloudmemory.repository.AccessGrantRepository;
import com.zeelshah.cloudmemory.repository.MemoryAllocationRepository;
import com.zeelshah.cloudmemory.repository.UserAccountRepository;
import com.zeelshah.cloudmemory.security.AuthenticatedUser;
import com.zeelshah.cloudmemory.security.EncryptedPayload;
import com.zeelshah.cloudmemory.security.KeyVault;
import com.zeelshah.cloudmemory.security.PostQuantumCrypto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The heart of the application. It connects the in-memory simulation (which node and which
 * addresses), the database (who owns what) and the cryptography (how the data is protected).
 */
@Service
public class CloudMemoryService {

    private static final int BYTES_PER_KB = 1024;

    private final CloudMemoryPool pool;
    private final MemoryAllocationRepository allocations;
    private final UserAccountRepository users;
    private final AccessGrantRepository grants;
    private final PostQuantumCrypto crypto;
    private final KeyVault keyVault;
    private final AccessControlService accessControl;
    private final SecurityLogService securityLog;

    public CloudMemoryService(CloudMemoryPool pool, MemoryAllocationRepository allocations,
                              UserAccountRepository users, AccessGrantRepository grants,
                              PostQuantumCrypto crypto, KeyVault keyVault,
                              AccessControlService accessControl, SecurityLogService securityLog) {
        this.pool = pool;
        this.allocations = allocations;
        this.users = users;
        this.grants = grants;
        this.crypto = crypto;
        this.keyVault = keyVault;
        this.accessControl = accessControl;
        this.securityLog = securityLog;
    }

    @Transactional
    public MemoryAllocation allocate(AuthenticatedUser user, int sizeKb, AllocationStrategy strategy, String label) {
        UserAccount owner = findUser(user.username());
        AllocationStrategy chosenStrategy = strategy == null ? AllocationStrategy.FIRST_FIT : strategy;

        CloudAllocation placed = pool.allocate(sizeKb, chosenStrategy, user.username());
        try {
            MemoryAllocation allocation = new MemoryAllocation(owner, placed.nodeName(),
                    placed.block().startAddress(), sizeKb, chosenStrategy, label, createKeyMaterial());
            MemoryAllocation saved = allocations.save(allocation);
            securityLog.record(user.username(), SecurityOperation.ALLOCATE, true,
                    sizeKb + " KB on " + placed.nodeName() + " at " + placed.block().startAddress()
                            + " (" + chosenStrategy + ")");
            return saved;
        } catch (RuntimeException e) {
            // The database write failed, so give the simulated memory back to keep both in step.
            pool.free(placed.nodeName(), placed.block().startAddress());
            throw e;
        }
    }

    @Transactional
    public void free(AuthenticatedUser user, Long allocationId) {
        MemoryAllocation allocation = findActive(allocationId);
        accessControl.requireOwnerOrAdmin(user, allocation, "free");
        pool.free(allocation.getNodeName(), allocation.getStartAddress());
        allocation.release();
        grants.deleteByAllocationId(allocationId);
        securityLog.record(user.username(), SecurityOperation.FREE, true, "Freed allocation " + allocationId);
    }

    @Transactional
    public void storeData(AuthenticatedUser user, Long allocationId, String text) {
        MemoryAllocation allocation = findActive(allocationId);
        accessControl.requireWriteAccess(user, allocation);
        requireNodeOnline(allocation);

        byte[] plaintext = text.getBytes(StandardCharsets.UTF_8);
        if (plaintext.length > allocation.getSizeKb() * BYTES_PER_KB) {
            throw new InvalidRequestException("Data is larger than the " + allocation.getSizeKb() + " KB block");
        }
        byte[] context = contextOf(allocation);
        KeyMaterial keys = allocation.getKeys();

        // 1. ML-KEM + AES-256-GCM encrypt the data. 2. ML-DSA signs the encrypted package.
        PublicKey kemPublicKey = crypto.publicKeyFromBytes(keys.kemPublicKey(), PostQuantumCrypto.kemAlgorithm());
        EncryptedPayload payload = crypto.encrypt(plaintext, kemPublicKey, context);
        byte[] signature = crypto.sign(payload.bytesToSign(context), loadSigningKey(keys));

        allocation.setStoredData(new StoredData(payload.kemCiphertext(), payload.iv(),
                payload.ciphertext(), signature, Instant.now()));
        Arrays.fill(plaintext, (byte) 0);
        securityLog.record(user.username(), SecurityOperation.STORE_DATA, true,
                "Stored " + text.length() + " characters in allocation " + allocationId);
    }

    @Transactional
    public String readData(AuthenticatedUser user, Long allocationId) {
        MemoryAllocation allocation = findActive(allocationId);
        accessControl.requireReadAccess(user, allocation);
        requireNodeOnline(allocation);
        StoredData stored = requireStoredData(allocation);

        // Check the signature first: data that fails it is never decrypted.
        if (!signatureIsValid(allocation, stored)) {
            securityLog.record(user.username(), SecurityOperation.READ_DATA, false,
                    "Signature check failed for allocation " + allocationId);
            throw new IntegrityVerificationException("Stored data failed its integrity check");
        }
        EncryptedPayload payload = new EncryptedPayload(stored.kemCiphertext(), stored.iv(), stored.ciphertext());
        byte[] plaintext = crypto.decrypt(payload, loadKemPrivateKey(allocation.getKeys()), contextOf(allocation));
        securityLog.record(user.username(), SecurityOperation.READ_DATA, true, "Read allocation " + allocationId);
        String text = new String(plaintext, StandardCharsets.UTF_8);
        Arrays.fill(plaintext, (byte) 0);
        return text;
    }

    @Transactional
    public boolean verifyIntegrity(AuthenticatedUser user, Long allocationId) {
        MemoryAllocation allocation = findActive(allocationId);
        accessControl.requireReadAccess(user, allocation);
        boolean valid = signatureIsValid(allocation, requireStoredData(allocation));
        securityLog.record(user.username(), SecurityOperation.VERIFY_INTEGRITY, valid,
                "Allocation " + allocationId + (valid ? " is intact" : " FAILED verification"));
        return valid;
    }

    @Transactional
    public void grantAccess(AuthenticatedUser user, Long allocationId, String targetUsername,
                            boolean canRead, boolean canWrite) {
        MemoryAllocation allocation = findActive(allocationId);
        accessControl.requireOwner(user, allocation, "share");
        if (targetUsername.equals(user.username())) {
            throw new InvalidRequestException("The owner already has full access");
        }
        UserAccount target = users.findByUsername(targetUsername)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown user: " + targetUsername));
        AccessGrant grant = grants.findByAllocationIdAndUserUsername(allocationId, targetUsername)
                .orElseGet(() -> new AccessGrant(allocation, target, canRead, canWrite));
        grant.update(canRead, canWrite);
        grants.save(grant);
        securityLog.record(user.username(), SecurityOperation.GRANT_ACCESS, true,
                targetUsername + " on allocation " + allocationId + ": read=" + canRead + ", write=" + canWrite);
    }

    @Transactional
    public void revokeAccess(AuthenticatedUser user, Long allocationId, String targetUsername) {
        MemoryAllocation allocation = findActive(allocationId);
        accessControl.requireOwner(user, allocation, "change sharing of");
        AccessGrant grant = grants.findByAllocationIdAndUserUsername(allocationId, targetUsername)
                .orElseThrow(() -> new ResourceNotFoundException(targetUsername + " has no access to allocation " + allocationId));
        grants.delete(grant);
        securityLog.record(user.username(), SecurityOperation.REVOKE_ACCESS, true,
                targetUsername + " on allocation " + allocationId);
    }

    @Transactional(readOnly = true)
    public MemoryAllocation get(AuthenticatedUser user, Long allocationId) {
        MemoryAllocation allocation = allocations.findById(allocationId)
                .orElseThrow(() -> new ResourceNotFoundException("Allocation " + allocationId + " does not exist"));
        accessControl.requireVisible(user, allocation);
        return allocation;
    }

    /** Administrators get everything. Other users get their own blocks plus active blocks shared with them. */
    @Transactional(readOnly = true)
    public List<MemoryAllocation> list(AuthenticatedUser user) {
        if (user.isAdmin()) {
            return allocations.findAllByOrderByCreatedAtDesc();
        }
        Map<Long, MemoryAllocation> visible = new LinkedHashMap<>();
        allocations.findByOwnerUsernameOrderByCreatedAtDesc(user.username())
                .forEach(allocation -> visible.put(allocation.getId(), allocation));
        for (AccessGrant grant : grants.findByUserUsername(user.username())) {
            visible.putIfAbsent(grant.getAllocation().getId(), grant.getAllocation());
        }
        return new ArrayList<>(visible.values());
    }

    @Transactional
    public void setNodeAvailability(AuthenticatedUser user, String nodeName, boolean available) {
        accessControl.requireAdmin(user, "change node availability");
        pool.setAvailability(nodeName, available);
        securityLog.record(user.username(), SecurityOperation.SET_NODE_AVAILABILITY, true,
                nodeName + (available ? " set online" : " set offline"));
    }

    /** The simulation lives in memory, so after a restart every active block is put back where it was. */
    @Transactional(readOnly = true)
    public void restoreSimulationFromDatabase() {
        for (MemoryAllocation allocation : allocations.findByStatus(AllocationStatus.ALLOCATED)) {
            pool.restore(allocation.getNodeName(), allocation.getStartAddress(),
                    allocation.getSizeKb(), allocation.getOwner().getUsername());
        }
    }

    private KeyMaterial createKeyMaterial() {
        KeyPair kemKeys = crypto.generateKemKeyPair();
        KeyPair signingKeys = crypto.generateSignatureKeyPair();
        return new KeyMaterial(
                kemKeys.getPublic().getEncoded(),
                keyVault.wrap(kemKeys.getPrivate().getEncoded()),
                signingKeys.getPublic().getEncoded(),
                keyVault.wrap(signingKeys.getPrivate().getEncoded()));
    }

    private boolean signatureIsValid(MemoryAllocation allocation, StoredData stored) {
        PublicKey verificationKey = crypto.publicKeyFromBytes(
                allocation.getKeys().signingPublicKey(), PostQuantumCrypto.signatureAlgorithm());
        EncryptedPayload payload = new EncryptedPayload(stored.kemCiphertext(), stored.iv(), stored.ciphertext());
        return crypto.verify(payload.bytesToSign(contextOf(allocation)), stored.signature(), verificationKey);
    }

    private PrivateKey loadKemPrivateKey(KeyMaterial keys) {
        return crypto.privateKeyFromBytes(keyVault.unwrap(keys.wrappedKemPrivateKey()), PostQuantumCrypto.kemAlgorithm());
    }

    private PrivateKey loadSigningKey(KeyMaterial keys) {
        return crypto.privateKeyFromBytes(keyVault.unwrap(keys.wrappedSigningPrivateKey()), PostQuantumCrypto.signatureAlgorithm());
    }

    /** Ties the ciphertext to one specific block, so it cannot be copied into another block unnoticed. */
    private byte[] contextOf(MemoryAllocation allocation) {
        String context = "allocation:" + allocation.getId() + ":" + allocation.getNodeName() + ":" + allocation.getStartAddress();
        return context.getBytes(StandardCharsets.UTF_8);
    }

    private StoredData requireStoredData(MemoryAllocation allocation) {
        if (allocation.getStoredData() == null) {
            throw new ResourceNotFoundException("No data has been stored in allocation " + allocation.getId());
        }
        return allocation.getStoredData();
    }

    private void requireNodeOnline(MemoryAllocation allocation) {
        if (!pool.isNodeAvailable(allocation.getNodeName())) {
            throw new NodeUnavailableException("Node " + allocation.getNodeName() + " is offline");
        }
    }

    private MemoryAllocation findActive(Long allocationId) {
        MemoryAllocation allocation = allocations.findById(allocationId)
                .orElseThrow(() -> new ResourceNotFoundException("Allocation " + allocationId + " does not exist"));
        if (!allocation.isActive()) {
            throw new ResourceNotFoundException("Allocation " + allocationId + " has already been freed");
        }
        return allocation;
    }

    private UserAccount findUser(String username) {
        return users.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Unknown user: " + username));
    }
}
