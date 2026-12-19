# Architecture

This document explains how the pieces of the project fit together and why they were built this way. For installation and the API, see the [README](../README.md).

## 1. Layers and responsibilities

~~~mermaid
flowchart LR
    subgraph web["Web layer"]
        AI["AuthInterceptor"]
        C["Controllers"]
        EH["GlobalExceptionHandler"]
    end
    subgraph logic["Service layer"]
        CMS["CloudMemoryService"]
        ACS["AccessControlService"]
        US["UserService"]
        SLS["SecurityLogService"]
        MS["MonitoringService"]
        FDS["FragmentationDemoService"]
    end
    subgraph blocks["Building blocks"]
        SIM["Memory simulation"]
        SEC["Cryptography"]
        JPA["JPA repositories"]
    end
    AI --> C --> CMS
    C --> US
    C --> MS
    C --> FDS
    CMS --> ACS
    CMS --> SIM
    CMS --> SEC
    CMS --> JPA
    ACS --> SLS
    US --> SLS
    CMS --> SLS
    EH -.-> C
~~~

| Layer | Classes | Rule of thumb |
|---|---|---|
| Web | `controller`, `AuthInterceptor`, `GlobalExceptionHandler` | Translate HTTP to method calls and exceptions to status codes. No business rules. |
| Service | `CloudMemoryService` and friends | All rules live here: who may do what, in which order the simulation, database and cryptography are used. |
| Simulation | `MemoryManager`, `CloudMemoryPool` | Plain Java, no Spring, no database. Easy to unit test and to explain. |
| Cryptography | `PostQuantumCrypto`, `KeyVault`, `EncryptedPayload` | Thin wrappers around Bouncy Castle and the JDK. No algorithm is implemented by hand. |
| Persistence | `model`, `repository` | JPA entities and Spring Data repositories. |

## 2. The memory simulation

### MemoryManager (one node)

A node is one contiguous region (for example 1024 KB). It is kept as an ordered list of blocks that **always covers the whole range without gaps or overlaps**. Each block is an immutable record (start address, size, free flag, owner).

~~~mermaid
flowchart TD
    A["allocate(size, strategy)"] --> B{"size greater than 0 and not larger than the region?"}
    B -- no --> X["InvalidRequestException"]
    B -- yes --> C["scan free blocks that are big enough"]
    C --> D{"strategy"}
    D -- FIRST_FIT --> E["take the first one found"]
    D -- BEST_FIT --> F["take the smallest one, lowest address on a tie"]
    E --> G{"any block found?"}
    F --> G
    G -- no --> Y["InsufficientMemoryException"]
    G -- yes --> H["split: free part before, allocated block, free part after"]
    H --> I["return the allocated block"]
~~~

Freeing a block marks it free and **merges it with free neighbours on both sides**, so two adjacent holes never stay separate. The method `reserve` puts a block at an exact address; it is used to rebuild the simulation from the database after a restart.

Every public method is `synchronized`, which is enough for a simulation of this size.

### CloudMemoryPool (several nodes)

The pool owns one `MemoryManager` per node plus an online/offline flag. A request goes to the **least-utilised online node whose largest free block is big enough**. Freeing works on the node that holds the block; freeing on an offline node is refused. `restore` works even for offline nodes, so a restart can rebuild everything.

## 3. Data flow

### Allocating

1. The controller passes the authenticated user and the request to `CloudMemoryService.allocate`.
2. The pool places the block (node and address).
3. Two key pairs are generated (ML-KEM-768 and ML-DSA-65); the private keys are wrapped by the `KeyVault`.
4. The allocation row is saved. If the save fails, the block is given back to the pool so that both stay in step.
5. An `ALLOCATE` event is written to the security log.

### Storing and reading

See the sequence diagram in the README. Two details matter:

- The **context** string `allocation:id:node:startAddress` is used as AES-GCM additional authenticated data and is part of the signed bytes. A valid ciphertext copied into another block fails both checks.
- On reading, the **signature is checked before anything is decrypted**. Corrupted or substituted data is rejected with 409 and logged.

### After a restart

The pool starts empty. `StartupRunner` asks the service to read every `ALLOCATED` row and call `pool.restore(...)`, so each block returns to its previous node and address. Then the optional administrator account is created. Sessions (tokens) and node availability are not persisted.

## 4. Security design

| Decision | Reason |
|---|---|
| One ML-KEM and one ML-DSA key pair **per allocation** | Limits the damage of a single key being exposed and keeps ownership of data clear. |
| Hybrid ML-KEM + AES-256-GCM | A KEM only agrees on a secret; the bulk data needs a fast symmetric cipher. This is the standard way to use a KEM. |
| Sign the encrypted package (encrypt-then-sign) | Integrity can be checked without decrypting, and tampering is rejected early. GCM adds a second, independent check. |
| Private keys wrapped with a master key from the environment | A leaked database alone does not reveal usable keys, and no secret is stored in the repository. |
| BCrypt for passwords | Slow, salted hash. A decoy hash is checked when the username is unknown, so a wrong username and a wrong password take similar time. |
| Random 32-byte bearer tokens kept in memory | Simple and easy to explain; they expire after 60 minutes and are removed on logout. |
| Administrator cannot read data | Administration (free a block, take a node offline) does not require seeing user data. |
| Security log written in its **own transaction** | A refused request throws an exception and rolls back the caller's transaction; the log entry of the refusal must survive that. |
| Generic message for cryptographic failures | Details go to the server log only, so error responses do not help an attacker. |
| Keys and ciphertext erased when a block is freed | Nothing readable remains in the row. |

### What is protected, and what is not

| Threat | Protected? |
|---|---|
| Someone obtains a copy of the database but not the master key | Yes: data and private keys are encrypted |
| Stored ciphertext is modified | Yes: signature check fails, data is not decrypted |
| A ciphertext is copied into another block | Yes: the context binding makes both checks fail |
| A user reads or changes another user's block | Yes: 403, logged |
| An attacker records ciphertext today and has a quantum computer later | Mitigated for key establishment and signatures by using ML-KEM and ML-DSA; AES-256 is considered adequate against known quantum attacks |
| Someone controls both the database and the master key (or the running server) | **No**: the server can decrypt by design |
| Network eavesdropping | **No**: the service speaks plain HTTP; use a TLS proxy |
| Password guessing | **Partly**: BCrypt slows it down, but there is no rate limiting or lockout |

## 5. Persistence

Entities: `UserAccount`, `MemoryAllocation` (with embedded `KeyMaterial` and `StoredData`), `AccessGrant`, `SecurityLogEntry`. The embedded types are Java records with `@Lob` byte arrays, so all key and ciphertext columns sit in the allocation row. The full table layout is in the README.

Allocation rows are **never deleted**. Freeing sets the status to `FREED`, records the time, and nulls the keys and data. This gives a complete allocation history.

## 6. Error handling

Services throw small, specific exceptions; `GlobalExceptionHandler` maps them once:

| Exception | HTTP status |
|---|---|
| `InvalidRequestException`, validation errors, unreadable JSON | 400 |
| `AuthenticationFailedException` | 401 |
| `UnauthorizedAccessException` | 403 |
| `ResourceNotFoundException` | 404 |
| `InsufficientMemoryException`, `IntegrityVerificationException` | 409 |
| `NodeUnavailableException` | 503 |
| `CryptoOperationException` | 500 (generic message) |

## 7. Implemented vs conceptual

The README contains the full table. In short: everything described in this document is implemented and covered by tests that ran on H2. Real cloud deployment, quantum hardware and quantum key distribution are **not** part of the project.
