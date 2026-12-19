# Cloud Memory Management with Quantum Encryption

An educational Java 21 / Spring Boot project that simulates how a cloud platform hands out memory to users, and protects the data placed in that memory with **post-quantum cryptography**.

> **Please read first: what this project is and is not**
>
> - It is a **classical software simulation**. It runs on an ordinary computer and uses no quantum hardware and no quantum key distribution.
> - "Quantum encryption" here means **post-quantum cryptography (PQC)**: ML-KEM (FIPS 203) and ML-DSA (FIPS 204), which are designed to resist attacks by future quantum computers. They are provided by the Bouncy Castle library. Nothing cryptographic was implemented from scratch.
> - The "cloud" is **simulated**: three in-process memory nodes. The project was **not deployed** to AWS, Azure, Google Cloud or any other provider.
> - The automated tests (42) and the demo session ran on an in-memory **H2** database. The MySQL configuration is provided and follows the same JPA code, but it was **not executed** in the environment where this was built (no MySQL server was available).

## Table of contents

1. [Overview](#overview)
2. [Problem statement](#problem-statement)
3. [Objectives](#objectives)
4. [Implemented vs conceptual](#implemented-vs-conceptual)
5. [Architecture](#architecture)
6. [Tech stack](#tech-stack)
7. [Features](#features)
8. [Algorithms](#algorithms)
9. [Cryptographic workflow](#cryptographic-workflow)
10. [Database structure](#database-structure)
11. [Installation and running](#installation-and-running)
12. [API documentation](#api-documentation)
13. [Testing](#testing)
14. [Screenshots](#screenshots)
15. [Limitations](#limitations)
16. [Future scope](#future-scope)
17. [Project structure](#project-structure)
18. [License](#license)

## Overview

Users register, sign in and ask the platform for a block of memory (for example 64 KB). The platform decides **which node** and **which addresses** the block gets, using classic operating-system allocation strategies (First Fit and Best Fit). The user can then store text in the block. The text is never stored in plain form: it is encrypted with a key agreed through ML-KEM, and the encrypted package is signed with ML-DSA so that any later change can be detected.

Owners can share a block with other users (read only, or read and write). An administrator can see and free blocks and take nodes offline, but **cannot read anyone's data**. Every important event, including refused requests, is written to a security log.

## Problem statement

Cloud platforms share physical memory between many tenants. Two problems follow:

1. **Placement and fragmentation.** Memory must be handed out and reclaimed efficiently. Poor strategies leave many small unusable gaps (external fragmentation).
2. **Long-term confidentiality.** Data encrypted today with classical public-key schemes (RSA, elliptic curves) could be recorded now and decrypted later if large quantum computers appear ("harvest now, decrypt later"). Key establishment and signatures therefore need quantum-resistant replacements.

This project explores both problems together in a small system that can be read, tested and explained end to end.

## Objectives

- Model variable-size memory partitions with First Fit, Best Fit, splitting and merging of free blocks.
- Simulate several cloud nodes, load balancing between them, and node outages.
- Protect stored data with a hybrid scheme: ML-KEM-768 + AES-256-GCM, signed with ML-DSA-65.
- Enforce access control (owner, grantee, administrator) and keep a security log.
- Keep the code small and readable enough to explain in a technical interview.

## Implemented vs conceptual

| Area | Status | Notes |
|---|---|---|
| First Fit / Best Fit allocation, split, merge, fragmentation metric | **Implemented and tested** | `MemoryManager` |
| Multiple simulated nodes, least-loaded placement, offline nodes | **Implemented and tested** | `CloudMemoryPool` |
| ML-KEM-768 key encapsulation (Bouncy Castle) | **Implemented and tested** | key sizes and round trips asserted in tests |
| AES-256-GCM encryption of data, context bound to the block | **Implemented and tested** | tamper and wrong-key cases tested |
| ML-DSA-65 signatures and integrity check | **Implemented and tested** | tampering detected through the API |
| Private keys wrapped under a master key before storage | **Implemented and tested** | master key from environment, never in the repo |
| Registration, BCrypt password hashing, bearer-token sessions | **Implemented and tested** | in-memory sessions |
| Owner / grant / administrator access rules | **Implemented and tested** | denials are logged |
| Security log, monitoring endpoints, fragmentation demo | **Implemented and tested** | |
| Persistence in MySQL via JPA | **Implemented, not run against MySQL** | tests use H2 in MySQL mode |
| Real cloud deployment (AWS, Azure, GCP) | **Not done** | nodes are in-process objects |
| Quantum hardware, quantum key distribution | **Not part of this project** | conceptual background only |
| TLS, rate limiting, persistent sessions, key rotation | **Not done** | see [Limitations](#limitations) |

## Architecture

The application is a classic layered Spring Boot service. Controllers translate HTTP, services hold the rules, and three independent building blocks do the real work: the memory simulation, the database, and the cryptography.

~~~mermaid
flowchart TB
    Client["Client (curl / Postman)"] -->|"HTTP + Bearer token"| Interceptor["AuthInterceptor"]
    Interceptor --> Controllers["Controllers: Auth, Allocation, Node, Monitoring"]
    Controllers --> Services["Services: UserService, CloudMemoryService, AccessControlService, SecurityLogService, MonitoringService"]
    Services --> Sim["Memory simulation: CloudMemoryPool and MemoryManager"]
    Services --> Crypto["Security layer: PostQuantumCrypto and KeyVault"]
    Services --> Repos["JPA repositories"]
    Repos --> DB[("MySQL (H2 in tests)")]
    Crypto -.->|"master key from environment"| Env["Environment variables"]
~~~

Storing data touches all three building blocks, in this order:

~~~mermaid
sequenceDiagram
    participant U as User
    participant C as CloudMemoryService
    participant A as AccessControlService
    participant K as KeyVault
    participant P as PostQuantumCrypto
    participant D as Database
    U->>C: PUT /api/allocations/id/data
    C->>A: may this user write?
    A-->>C: yes (or 403 and a log entry)
    C->>K: unwrap ML-DSA private key
    C->>P: ML-KEM encapsulate, AES-256-GCM encrypt
    C->>P: ML-DSA sign (context, KEM ciphertext, IV, ciphertext)
    C->>D: save ciphertext, IV, KEM ciphertext, signature
    C-->>U: 200 stored
~~~

A longer description, the allocation flowchart and the design decisions are in [docs/architecture.md](docs/architecture.md).

## Tech stack

| Purpose | Technology |
|---|---|
| Language / build | Java 21, Maven |
| Framework | Spring Boot 3.5.16 (web, data-jpa, validation) |
| Database | MySQL 8 (application), H2 in MySQL mode (automated tests) |
| Post-quantum cryptography | Bouncy Castle `bcprov-jdk18on` 1.87 (ML-KEM-768, ML-DSA-65) |
| Symmetric encryption | AES-256-GCM from the JDK |
| Password hashing | BCrypt from `spring-security-crypto` (no Spring Security filter chain is used) |
| Tests | JUnit 5, Spring MockMvc |

## Features

- **Memory management engine** with First Fit and Best Fit, block splitting, merging of neighbouring free blocks, and an external-fragmentation metric.
- **Cloud simulation** with configurable nodes, least-loaded placement, node outages, and restoring every block to its previous address after a restart.
- **Hybrid post-quantum protection** of stored data with integrity verification before every read.
- **Access control**: owner, read/write grants, administrator without data access.
- **Security log** of logins, allocations, reads, writes, grants and refusals. Refusals are saved even though the request fails.
- **Monitoring**: utilisation per node and overall, allocation history, and a built-in experiment comparing the two allocation strategies.
- **Safe defaults**: no secrets in the repository, generic error messages for cryptographic failures, keys and data erased when a block is freed.

## Algorithms

### First Fit and Best Fit

Both strategies look at the free blocks of one node:

- **First Fit** takes the lowest-address free block that is large enough. It is fast and simple.
- **Best Fit** takes the smallest free block that is large enough, which leaves bigger blocks intact but can leave tiny leftovers. Ties go to the lower address.

If the chosen block is larger than the request it is **split**: the front part is allocated, the remainder stays free. When a block is freed it is **merged** with free neighbours on both sides.

External fragmentation is reported as:

~~~text
externalFragmentation % = 100 x (1 - largestFreeBlock / totalFreeMemory)
~~~

0 % means all free memory is one block; values near 100 % mean it is scattered in small pieces.

### Strategy experiment (built in)

`GET /api/monitoring/fragmentation-demo` runs a fixed experiment on a throw-away 100 KB region with free holes of 30 KB (at address 10), 20 KB (at 50) and 20 KB (at 80). It then requests 15 KB:

| Strategy | 15 KB lands at | Fragmentation after | Can a following 25 KB request still be served? |
|---|---|---|---|
| First Fit | 10 | 63.64 % | No |
| Best Fit | 50 | 45.45 % | Yes |

(Values taken from a real run, see [docs/sample-session.md](docs/sample-session.md).) Best Fit won here; that is a property of this scenario, not a universal rule.

### Node selection

A request goes to the **least-utilised online node** that has a free block large enough. Offline nodes receive no new blocks.

## Cryptographic workflow

Three tools, three different jobs:

| Tool | Standard | Job in this project |
|---|---|---|
| ML-KEM-768 | FIPS 203 | Lets the server establish a fresh 256-bit secret for each stored item. It does not encrypt the data itself. |
| AES-256-GCM | NIST SP 800-38D | Encrypts the data with that secret and authenticates it. |
| ML-DSA-65 | FIPS 204 | Signs the encrypted package so that any change is detected. |

**Each allocation gets its own ML-KEM key pair and its own ML-DSA key pair** at creation. Public keys are stored as they are. Private keys are encrypted with AES-256-GCM under a **master key** (32 random bytes, supplied by an environment variable) before they are stored.

**Storing data**

1. ML-KEM-768 encapsulation against the block's public key yields a shared secret and a KEM ciphertext (1088 bytes).
2. The shared secret is used as an AES-256 key. A random 12-byte IV is generated. The data is encrypted with AES-GCM; the string `allocation:id:node:startAddress` is authenticated as additional data, so a ciphertext cannot be moved into another block unnoticed.
3. The block's ML-DSA private key is unwrapped with the master key and signs a length-prefixed concatenation of context, KEM ciphertext, IV and ciphertext (signature: 3309 bytes).
4. KEM ciphertext, IV, ciphertext and signature are saved. The plain text is never saved.

**Reading data**

1. The signature is verified first. If it fails, the data is **not decrypted**; the API answers 409 and the failure is logged.
2. The ML-KEM private key is unwrapped, the shared secret is recovered, and AES-GCM decrypts and authenticates the data.

**Freeing a block** removes its keys, ciphertext and signature from the database row. The row remains as history.

**Important scope note:** the server holds the (wrapped) private keys, so this is *encryption at rest with post-quantum key establishment*, **not end-to-end encryption**. Someone who controls both the database and the master key can decrypt the data.

## Database structure

Tables are created by Hibernate (`ddl-auto=update`).

~~~mermaid
erDiagram
    USER_ACCOUNTS ||--o{ MEMORY_ALLOCATIONS : owns
    MEMORY_ALLOCATIONS ||--o{ ACCESS_GRANTS : "shared through"
    USER_ACCOUNTS ||--o{ ACCESS_GRANTS : "receives"
    USER_ACCOUNTS {
        bigint id PK
        varchar username UK
        varchar password_hash
        varchar role
    }
    MEMORY_ALLOCATIONS {
        bigint id PK
        bigint owner_id FK
        varchar node_name
        int start_address
        int size_kb
        varchar strategy
        varchar label
        varchar status
        datetime created_at
        datetime freed_at
        blob kem_public_key
        blob kem_private_key_wrapped
        blob signing_public_key
        blob signing_private_key_wrapped
        blob data_kem_ciphertext
        varbinary data_iv
        blob data_ciphertext
        blob data_signature
        datetime data_stored_at
    }
    ACCESS_GRANTS {
        bigint id PK
        bigint allocation_id FK
        bigint user_id FK
        boolean can_read
        boolean can_write
    }
    SECURITY_LOG {
        bigint id PK
        datetime timestamp
        varchar username
        varchar operation
        boolean success
        varchar details
    }
~~~

`ACCESS_GRANTS` has a unique constraint on (allocation, user). `SECURITY_LOG` keeps the username as text, because failed logins can name users that do not exist.

## Installation and running

### Prerequisites

- JDK 21
- Maven 3.9+
- MySQL 8 (or run only the tests, which need no MySQL)

### 1. Prepare MySQL

~~~sql
CREATE DATABASE cloud_memory;
CREATE USER 'cloudmemory'@'localhost' IDENTIFIED BY '<choose-a-strong-password>';
GRANT ALL PRIVILEGES ON cloud_memory.* TO 'cloudmemory'@'localhost';
~~~

### 2. Set the configuration through environment variables

No secret is stored in the repository. The application refuses to start without a valid master key.

~~~bash
export CLOUDMEMORY_DB_PASSWORD='<the password from step 1>'
export CLOUDMEMORY_MASTER_KEY="$(openssl rand -base64 32)"   # keep this safe: losing it makes stored keys unusable
export CLOUDMEMORY_ADMIN_PASSWORD='<optional: creates an administrator account on first start>'
~~~

Optional overrides: `CLOUDMEMORY_DB_URL` (default `jdbc:mysql://localhost:3306/cloud_memory...`), `CLOUDMEMORY_DB_USER` (default `cloudmemory`), `CLOUDMEMORY_ADMIN_USER` (default `admin`). The simulated nodes are configured in `src/main/resources/application.properties` as `cloudmemory.cloud.nodes=node-1:1024,node-2:2048,node-3:1024` (name:sizeInKB).

### 3. Run

~~~bash
mvn spring-boot:run
~~~

The API is then available at `http://localhost:8080/api`. The server speaks plain HTTP; put it behind a TLS-terminating proxy for anything beyond local experiments.

## API documentation

All endpoints except register and login need the header `Authorization: Bearer <token>`. Errors are JSON: `{"timestamp", "status", "error", "message"}`.

| Method | Path | Who | Purpose |
|---|---|---|---|
| POST | `/api/auth/register` | public | Create an account (username 3-32 letters, digits, underscore; password 8-72 characters) |
| POST | `/api/auth/login` | public | Returns a token valid for 60 minutes |
| POST | `/api/auth/logout` | signed in | Invalidates the token |
| POST | `/api/allocations` | signed in | Allocate memory: `{"sizeKb":64,"strategy":"BEST_FIT","label":"x"}` (strategy and label optional; default FIRST_FIT) |
| GET | `/api/allocations` | signed in | Your blocks plus blocks shared with you (administrator: all) |
| GET | `/api/allocations/{id}` | owner, grantee, admin | Details of one block (never keys or ciphertext) |
| DELETE | `/api/allocations/{id}` | owner, admin | Free the block and erase its keys and data |
| PUT | `/api/allocations/{id}/data` | owner, write grant | Encrypt, sign and store `{"data":"text"}` |
| GET | `/api/allocations/{id}/data` | owner, read grant | Verify, decrypt and return the data |
| GET | `/api/allocations/{id}/verify` | owner, read grant | Check the ML-DSA signature only |
| POST | `/api/allocations/{id}/permissions` | owner | Grant access: `{"username":"bob","canRead":true,"canWrite":false}` |
| DELETE | `/api/allocations/{id}/permissions/{username}` | owner | Revoke access |
| GET | `/api/nodes` | signed in | Status of every node |
| PATCH | `/api/nodes/{name}/availability` | admin | Take a node offline or online: `{"available":false}` |
| GET | `/api/monitoring/summary` | signed in | Utilisation and fragmentation, overall and per node |
| GET | `/api/monitoring/allocation-history` | signed in | Your allocations including freed ones |
| GET | `/api/monitoring/security-log` | signed in | Latest 200 events (administrator: everyone's, others: own) |
| GET | `/api/monitoring/fragmentation-demo` | signed in | First Fit vs Best Fit experiment |

| Status | Meaning |
|---|---|
| 400 | Invalid input (validation, unreadable JSON, data larger than the block, duplicate username) |
| 401 | Missing, wrong or expired credentials or token |
| 403 | Signed in but not allowed (also logged) |
| 404 | Unknown block or user, block already freed, or no data stored yet |
| 409 | Not enough memory, or stored data failed its integrity check |
| 503 | The node holding the block is offline |
| 500 | A cryptographic operation failed (details only in the server log) |

### Example session

~~~bash
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
     -d '{"username":"alice","password":"alice-password-1"}'

TOKEN=$(curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
     -d '{"username":"alice","password":"alice-password-1"}' | python3 -c 'import sys,json;print(json.load(sys.stdin)["token"])')

curl -s -X POST localhost:8080/api/allocations -H "Authorization: Bearer $TOKEN" \
     -H 'Content-Type: application/json' -d '{"sizeKb":64,"strategy":"BEST_FIT"}'

curl -s -X PUT localhost:8080/api/allocations/1/data -H "Authorization: Bearer $TOKEN" \
     -H 'Content-Type: application/json' -d '{"data":"Quarterly report: confidential"}'

curl -s localhost:8080/api/allocations/1/data -H "Authorization: Bearer $TOKEN"
~~~

A complete captured session, including the refusals, is in [docs/sample-session.md](docs/sample-session.md).

## Testing

~~~bash
mvn test
~~~

The suite has **42 tests** and passed in the build environment (JDK 21, Maven 3.9.11):

| Test class | Tests | Covers |
|---|---|---|
| `MemoryManagerTest` | 9 | First Fit and Best Fit choices, splitting, merging, fragmentation figures, invalid requests, restoring a block at its original address |
| `CloudMemoryPoolTest` | 6 | load spreading across nodes, offline nodes, refused requests, combined status, unknown and duplicate nodes |
| `PostQuantumCryptoTest` | 12 | real ML-KEM-768 and ML-DSA-65 objects, round trip, fresh randomness, wrong key, tampered ciphertext, ciphertext moved to another block, signatures, key encoding, key vault wrap/unwrap, wrong master key, master key length |
| `ApiIntegrationTest` | 15 | the whole REST API with the real cryptography: register/login/logout, encrypted storage, tamper detection, free and erase, access refusals and their log entries, sharing, administrator limits, node outage, monitoring, strategy demo, validation errors, restart recovery |

Notes on what the tests do and do not prove:

- The integration tests run against **H2 in MySQL compatibility mode**, not against a MySQL server. They use a random master key and administrator password generated per run.
- During development the tamper test was confirmed to fail when the signature check was deliberately disabled, so it does check what it claims to.
- Tests do not cover concurrency under load, performance, or a real network.

## Screenshots

The project is a REST API without a graphical interface, so there are no UI screenshots. Evidence of the running system is kept as text instead: [docs/sample-session.md](docs/sample-session.md) holds output captured from a real run of the application. The `screenshots/` folder is reserved for images should a front end be added; see [screenshots/README.md](screenshots/README.md).

## Limitations

- **Simulation only.** Nodes are objects in one JVM. There is no network, no real isolation between tenants and no real memory is managed. The stored text lives, encrypted, in the database; the simulation tracks addresses and ownership.
- **Not end-to-end encryption.** The server can decrypt (see the scope note above). Anyone with the database and the master key can read the data.
- **Master key handling is basic.** One key from an environment variable, no rotation, no HSM or key management service. Losing it makes all stored private keys unusable.
- **Sessions are in memory.** They end when the application restarts and do not work across several instances.
- **No rate limiting or account lockout** on login, and the server speaks plain HTTP.
- **Node availability is not persisted.** After a restart every node is online again.
- **Database and simulation are not one atomic transaction.** If the database write fails the simulated memory is given back, but a crash between the two steps could leave them out of step until the next restart restores from the database.
- **MySQL was not exercised** in the build environment; tests used H2 in MySQL mode.
- **Not audited.** The cryptography comes from Bouncy Castle and the JDK, but the way it is combined here has not been reviewed by a security professional. Do not use this to protect real secrets.

## Future scope

- Run against a real MySQL instance in CI (for example with Testcontainers).
- Persistent sessions or signed tokens, rate limiting, TLS configuration.
- Key rotation and envelope encryption through a key management service.
- A small web dashboard for node status and the allocation map.
- More strategies (Next Fit, Worst Fit, buddy system) and compaction.
- Concurrency stress tests.

## Project structure

~~~text
src/main/java/com/zeelshah/cloudmemory
  memory/          MemoryManager, MemoryBlock, MemoryStatus, AllocationStrategy
  cloud/           CloudMemoryPool, MemoryNode, CloudAllocation, NodeStatus
  security/        PostQuantumCrypto, KeyVault, EncryptedPayload, TokenService, AuthInterceptor
  service/         CloudMemoryService, AccessControlService, UserService, SecurityLogService, MonitoringService, FragmentationDemoService
  controller/      AuthController, AllocationController, NodeController, MonitoringController
  model/           JPA entities and enums
  repository/      Spring Data repositories
  dto/             Request and response records
  configuration/   Wiring, startup recovery
  exception/       Exceptions and the global error handler
src/main/resources application.properties (all secrets come from the environment)
src/test/java      unit and integration tests
src/test/resources H2 test configuration
docs/              architecture notes and a captured sample session
screenshots/       reserved for images (see its README)
~~~

## License

Released under the [MIT License](LICENSE).
