# High-Level Design — DePIN VPN Node Registry & Reputation Service

## 1. Problem Statement

Decentralized VPN networks (DePIN — Decentralized Physical Infrastructure Networks) like
Erebrus/NetSepio let anyone run a VPN exit node and earn incentives. This creates a core
trust problem the centralized VPN world never had:

1. **Discovery** — clients need to find nodes: endpoint, region, capacity.
2. **Trust** — why should a client believe a node is fast, reliable, or even honest?
   The registry operator itself must not be able to fabricate reputations.
3. **Sybil resistance** — nothing stops one operator from registering 500 fake nodes
   unless identity and telemetry are cryptographically anchored.

This service is the **registry + reputation layer** of such a network: the piece that
makes an untrusted, permissionless fleet of nodes legible and rankable without a
central party anyone has to trust blindly.

## 2. Design Goals

| Goal | How the design achieves it |
|---|---|
| Trust-minimized telemetry | Every heartbeat is Ed25519-signed by the node; the registry stores the raw signed evidence |
| Verifiable reputation | Scores are recomputed from signed inputs on a fixed schedule; Merkle roots of score windows are anchored (on-chain in production) |
| No passwords, no accounts | Operators authenticate with wallet signatures (sign-in-with-wallet), same as Aptos/Solana dApps |
| Horizontally scalable ingestion | Stateless API tier; heartbeat path is append-only and partitionable by node |
| Public auditability | All reads are unauthenticated — a DePIN registry is a public good |

Non-goals: payment/incentive settlement (belongs on-chain), the VPN data plane itself
(WireGuard tunnels are orthogonal), node key custody.

## 3. System Architecture

```mermaid
flowchart LR
    subgraph Node Operator Side
        NA[Node Agent<br/>Python daemon on VPN server]
        WG[WireGuard]
        OW[Operator Wallet<br/>browser / Petra / Phantom]
    end

    subgraph Registry Platform
        FE[React SPA<br/>dashboard + operator console]
        API[Spring Boot API<br/>stateless, horizontally scaled]
        RS[Reputation Engine<br/>scheduled scorer]
        MA[Merkle Anchorer<br/>windowed tree builder]
        DB[(PostgreSQL)]
        PROM[Prometheus metrics]
    end

    CHAIN[[Blockchain<br/>Aptos/Solana — production anchor]]

    NA -- signed heartbeats<br/>Ed25519 --> API
    OW -- sign-in-with-wallet<br/>challenge-response --> API
    FE -- REST/JSON --> API
    API --> DB
    RS --> DB
    MA --> DB
    MA -. one tx per window .-> CHAIN
    API --> PROM
```

### Components

| Component | Responsibility | Technology |
|---|---|---|
| React SPA | Public dashboard (leaderboard, network stats), operator console (register/retire nodes) | React 18, Vite, `@noble/ed25519` for browser-side signing |
| API service | Auth challenge/verify, node CRUD, heartbeat ingestion, public reads | Spring Boot 3, Java 17, JWT (jjwt) |
| Reputation engine | Periodic weighted scoring from signed telemetry | Spring `@Scheduled`, pure functions over persisted inputs |
| Merkle anchorer | Builds SHA-256 Merkle tree per scoring window; root is the on-chain anchor payload | Java stdlib crypto |
| Node agent | Daemon on each VPN server: signs and submits heartbeats, survives restarts with durable sequence counter | Python, `cryptography` lib |
| PostgreSQL | Nodes, immutable heartbeat evidence log, score snapshots, anchors | JPA/Hibernate |

## 4. Key Flows

### 4.1 Wallet Authentication (sign-in-with-wallet)

```mermaid
sequenceDiagram
    participant W as Operator Wallet
    participant API as Registry API

    W->>API: POST /api/auth/nonce {publicKey}
    API-->>W: challenge message<br/>"DePIN Node Registry login\nnonce: <uuid>"
    Note over W: wallet signs UTF-8 bytes<br/>with Ed25519 private key
    W->>API: POST /api/auth/verify {publicKey, signature}
    Note over API: consume nonce (single-use, 5-min TTL)<br/>verify Ed25519 signature<br/>derive wallet address = SHA256(pubkey)[0:20]
    API-->>W: JWT (2h TTL)
```

No passwords exist anywhere in the system. Possession of the private key *is* the
identity — the same model Erebrus uses with Aptos wallets. Replay is impossible:
nonces are single-use and time-boxed.

### 4.2 Node Registration & Heartbeat Ingestion

```mermaid
sequenceDiagram
    participant OP as Operator
    participant API as Registry API
    participant NA as Node Agent
    participant DB as PostgreSQL

    OP->>API: POST /api/nodes/register (JWT)<br/>{nodePublicKey, endpoint, region}
    API->>DB: insert node (status=ACTIVE)
    loop every 5 minutes
        NA->>NA: collect wg metrics<br/>seq++, build canonical payload
        NA->>NA: Ed25519-sign payload with node key
        NA->>API: POST /api/nodes/{id}/heartbeat {metrics, seq, signature}
        Note over API: reject if seq ≤ last seq (replay)<br/>reject if clock skew > 10 min<br/>verify signature against registered node key
        API->>DB: append immutable heartbeat<br/>update rolling EMA aggregates
    end
```

Key decisions:

- **The node key is separate from the operator wallet key.** The agent signs
  autonomously; exposing the operator's key on a server would be unacceptable.
  This mirrors real-world separation of validator keys and withdrawal keys.
- **Heartbeats are self-authenticating** — the signature is the credential, so the
  ingestion path does not depend on the operator's JWT session.
- **Immutable evidence log.** Heartbeats are never updated or deleted. If the
  registry operator lies about a score, the signed inputs are right there to
  recompute from — fraud is detectable, not just preventable.

### 4.3 Reputation Scoring & Anchoring

```
score ∈ [0,100] = 100 × ( 0.40 × uptime
                        + 0.25 × latencyScore
                        + 0.20 × bandwidthScore
                        + 0.15 × longevity )
```

- `uptime` = heartbeats received / expected (288/day at 5-min cadence), clamped to [0,1]
- `latencyScore` = 1 − avgLatency/300ms, clamped
- `bandwidthScore` = avgBandwidth/1000Mbps, clamped
- `longevity` = nodeAge/90 days, clamped — cheap Sybil disincentive: fresh nodes
  cannot max out reputation instantly

Every scoring window, snapshots are Merkleized:

```mermaid
flowchart TD
    L1["H(node1:92.5:t)"] --- R1["H(L1+L2)"]
    L2["H(node2:88.1:t)"] --- R1
    L3["H(node3:71.0:t)"] --- R2["H(L3+L3)"]
    R1 --- ROOT["MERKLE ROOT<br/>→ anchored on-chain"]
    R2 --- ROOT
```

One hash per window goes on-chain (constant cost regardless of fleet size). Anyone can
then verify "node X scored Y at time T" with a Merkle proof — the registry cannot
retroactively edit history without the chain noticing. This is the same
anchoring pattern used by certificate transparency and L2 rollups.

## 5. Data Model (logical)

```
vpn_nodes        ──< heartbeats          (1:N, append-only evidence)
vpn_nodes        ──< score_snapshots     (1:N, derived, reproducible)
merkle_anchors   independent windowed aggregate over score_snapshots
```

See [LLD.md](LLD.md) for full schema, indexes, and constraints.

## 6. Scalability & Performance

| Dimension | Current design | Scaling path |
|---|---|---|
| Heartbeat ingestion | Synchronous REST write, append-only row | Stateless API replicas behind LB; partition `heartbeats` by node_id; Kafka in front of ingestion for burst absorption (100k+ nodes) |
| Reads | Indexed queries on status/region; leaderboard is a sorted index scan | Read replicas; Redis cache for leaderboard with 60s TTL |
| Scoring | Single scheduled pass, O(nodes) | Shard scoring by node range across workers; it is embarrassingly parallel since inputs are immutable |
| Anchoring | O(leaves) hashing per window, one tiny output | Unchanged at any scale — this is why Merkle anchoring exists |
| Database | Single PostgreSQL | Citus/managed Postgres; heartbeats table is the only high-volume one and is write-only cold data → archive partitions to S3 |

Expected load math: 10,000 nodes × 288 heartbeats/day ≈ 33 writes/sec average —
trivial for a single instance today; the design headroom is what matters.

## 7. Security Analysis

| Threat | Mitigation |
|---|---|
| Heartbeat forgery | Ed25519 signature required; key pinned at registration |
| Heartbeat replay | Monotonic sequence + 10-minute clock-skew window |
| Registry operator inflating scores | Immutable signed inputs + public recompute + on-chain Merkle anchor |
| Operator key theft | Node keys are separate, low-value, rotatable; operator key never leaves the wallet |
| Sybil nodes | Longevity component + cost of sustained real bandwidth; full mitigation is on-chain stake (documented extension) |
| JWT theft | 2h TTL, stateless, no refresh tokens; worst case is node metadata manipulation, not fund access |
| DoS on ingestion | Sequence pre-check rejects replays before signature verification cost; rate limiting at LB (documented) |

Honest limitation: a node can lie *in* its own heartbeats (report fake bandwidth).
Production mitigation is independent measurement — probe nodes from oracle monitors
and score the discrepancy. The architecture supports this (a probe is just another
signed telemetry source), noted as future work.

## 8. Deployment Topology

```mermaid
flowchart LR
    subgraph Internet
        U[Users / operators]
        NA2[Node agents worldwide]
    end
    subgraph Docker Compose / Render
        NGX[Nginx + React static]
        API2[Spring Boot ×N]
        PG[(PostgreSQL)]
    end
    U --> NGX
    NA2 --> API2
    NGX --> API2
    API2 --> PG
```

CI/CD: GitHub Actions builds and tests backend + frontend on every push (see `.github/workflows/ci.yml`).

## 9. Future Extensions

1. **On-chain anchoring** — submit each window root to an Aptos/Solana program; store `chainTxHash` on the anchor row (schema already has the column).
2. **Oracle probing** — independent measurement nodes that score reported-vs-observed honesty.
3. **Stake-weighted Sybil resistance** — require bonded stake at registration, slashed on proven telemetry fraud.
4. **Client-side node selection API** — latency-aware, reputation-weighted endpoint recommendation for VPN clients.
5. **Post-quantum migration** — hybrid Ed25519+ML-DSA signatures as PQ networks (NetSepio markets PQ-readiness) mature.
