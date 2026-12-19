# Low-Level Design — DePIN VPN Node Registry & Reputation Service

Companion to [HLD.md](HLD.md). This document covers package structure, classes,
API contracts, database schema, and the exact algorithms used.

## 1. Backend Package Structure

```
com.depin.registry
├── NodeRegistryApplication        @SpringBootApplication, @EnableScheduling
├── config
│   ├── WebConfig                  CORS + interceptor registration
│   ├── AuthInterceptor            JWT guard for operator-only endpoints
│   ├── StatusScheduler            periodic node liveness transitions
│   └── DemoDataSeeder             seeds demo fleet (disabled in prod profile)
├── auth
│   ├── AuthController             /api/auth/nonce, /api/auth/verify
│   ├── NonceService               single-use, time-boxed challenge store
│   ├── JwtService                 HS256 issue/parse, 2h TTL
│   └── SignatureVerifier          Ed25519 verification, wallet address derivation
├── node
│   ├── VpnNode                    entity
│   ├── Heartbeat                  entity (immutable evidence)
│   ├── VpnNodeRepository / HeartbeatRepository
│   ├── NodeService                registration, ingestion, lifecycle logic
│   └── NodeController             /api/nodes/**
├── reputation
│   ├── ReputationService          scoring algorithm + scheduler
│   ├── ScoreSnapshot / ScoreSnapshotRepository
│   ├── MerkleAnchorService        windowed Merkle tree builder
│   ├── MerkleAnchor / MerkleAnchorRepository
│   └── ReputationController       /api/reputation/**
└── metrics
    └── NetworkStatsController     /api/stats/network
```

## 2. Cryptographic Details

### 2.1 Ed25519 verification (`SignatureVerifier`)

Java 17 ships EdDSA natively (JEP 339). The tricky part: wallets pass around the
**raw 32-byte** public key, but the JDK wants X.509 `SubjectPublicKeyInfo` encoding.
The SPKI structure for Ed25519 (RFC 8410) is a fixed 12-byte prefix followed by the
raw key:

```
302a300506032b6570032100 || <32 raw key bytes>
```

The verifier hex-decodes key and signature, length-checks (32/64 bytes), reconstructs
the SPKI, and verifies the UTF-8 message bytes. Any exception → `false` (never throws
into the request path).

### 2.2 Wallet address derivation

```
walletAddress = "0x" + SHA256(rawPublicKey).hex[0:40]
```

Deterministic, collision-resistant enough for a display identity, and mirrors how
Aptos derives account addresses from Ed25519 public keys (they use SHA3-256 with a
scheme suffix byte — switching is a one-line change documented in the code).

### 2.3 Login challenge format

```
DePIN Node Registry login\nnonce: <uuid4>
```

Signed as UTF-8 bytes. Nonce properties: single-use (consumed before verification —
a verify attempt, even failed, destroys it), 5-minute TTL, per-key storage in a
`ConcurrentHashMap`. In-memory is correct for a single replica; multi-replica
deployments move this to Redis (noted in code comments).

### 2.4 Heartbeat canonical payload

```
heartbeat|{nodeId}|{sequence}|{nodeTimestampEpochMs}|{latencyMs}|{bandwidthMbps}|{bytesServed}|{activePeers}
```

Pipe-delimited, fixed field order, no ambiguity — canonicalization matters because
the signature is over exact bytes. NodeService.canonicalPayload() is the single
source of truth; the Python agent reimplements it character-for-character (both are
tested against the same vectors in `docs/test-vectors.md` — future work).

## 3. API Contract

### Auth

| Method | Path | Auth | Request | Response |
|---|---|---|---|---|
| POST | `/api/auth/nonce` | none | `{publicKey}` | `{message}` |
| POST | `/api/auth/verify` | none | `{publicKey, signature}` | `{token, walletAddress}` or 401 |

### Nodes

| Method | Path | Auth | Notes |
|---|---|---|---|
| GET | `/api/nodes` | none | optional `?region=` `?status=` filters |
| GET | `/api/nodes/{id}` | none | full node detail |
| GET | `/api/nodes/leaderboard` | none | ACTIVE nodes sorted by reputation desc |
| POST | `/api/nodes/register` | JWT | `{nodePublicKey, wireguardEndpoint, region, isp?}` |
| POST | `/api/nodes/{id}/heartbeat` | node signature | `{latencyMs, bandwidthMbps, bytesServedSinceLast, activePeers, sequence, nodeTimestampEpochMs, signature}` |
| POST | `/api/nodes/{id}/retire` | JWT (owner only) | ownership checked against JWT wallet |

### Reputation & stats

| Method | Path | Notes |
|---|---|---|
| GET | `/api/reputation/nodes/{id}/history` | score snapshots, newest first |
| GET | `/api/reputation/anchors/latest` | latest Merkle root + window |
| GET | `/api/reputation/anchors` | all anchors |
| GET | `/api/stats/network` | dashboard aggregates |
| GET | `/actuator/prometheus` | Micrometer metrics scrape |

### Error format

All errors: `{"error": "human readable message"}` with appropriate status codes
(400 validation, 401 auth, 403 ownership, 404 missing, 409 replay, 410 retired).

## 4. Database Schema

### vpn_nodes

| Column | Type | Notes |
|---|---|---|
| id | BIGSERIAL PK | |
| owner_wallet | VARCHAR | indexed — operator lookups |
| node_public_key | VARCHAR(64) | hex, pinned at registration |
| wireguard_endpoint | VARCHAR | host:port |
| region | VARCHAR | indexed — client geo-selection |
| isp | VARCHAR | nullable |
| status | ENUM(PENDING, ACTIVE, DEGRADED, OFFLINE, RETIRED) | indexed — hot filter |
| uptime_percent_30d | DOUBLE | rolling |
| avg_latency_ms | DOUBLE | EMA, α=0.3 |
| avg_bandwidth_mbps | DOUBLE | EMA, α=0.3 |
| total_bytes_served | BIGINT | monotonic accumulator |
| active_peers | INT | last reported |
| reputation_score | DOUBLE | recomputed by scheduler |
| registered_at | TIMESTAMP | longevity input |
| last_heartbeat_at | TIMESTAMP | liveness input |

### heartbeats (append-only, never UPDATE/DELETE)

| Column | Type | Notes |
|---|---|---|
| id | BIGSERIAL PK | |
| node_id | BIGINT | composite index (node_id, received_at) |
| received_at | TIMESTAMP | server clock — authoritative |
| node_timestamp | TIMESTAMP | node clock — skew-checked only |
| latency_ms / bandwidth_mbps | DOUBLE | |
| bytes_served_since_last | BIGINT | |
| active_peers | INT | |
| sequence | BIGINT | per-node monotonic; replay enforced in service layer |
| signature | VARCHAR(128) | hex Ed25519 signature of canonical payload |

### score_snapshots

`id, node_id, score, computed_at` — index (node_id, computed_at) for history queries.

### merkle_anchors

`id, merkle_root(64), window_start, window_end, leaf_count, leaves_json, chain_tx_hash(nullable)`

`leaves_json` is stored so inclusion proofs can be served later without recomputation.
`chain_tx_hash` is the forward-compat column for on-chain submission.

## 5. Algorithms

### 5.1 Rolling aggregates (EMA)

```java
ema(prev, sample) = prev == 0 ? sample : 0.7*prev + 0.3*sample
```

Chosen over sliding window: O(1) memory and no window-management complexity. The
first sample seeds the average directly (avoids cold-start drag to zero).

### 5.2 Liveness state machine

```
                heartbeat received
PENDING ───────────────────────────► ACTIVE
ACTIVE ── silent > 5 min ──► DEGRADED
ACTIVE/DEGRADED ── silent > 15 min ──► OFFLINE
OFFLINE ── heartbeat received ──► ACTIVE
any ── owner calls retire ──► RETIRED (terminal)
```

Evaluated every 60s by `StatusScheduler`. Heartbeat ingestion also performs the
OFFLINE/PENDING→ACTIVE transition inline so recovery is immediate rather than
wait-for-scheduler.

### 5.3 Reputation computation

Pure function of (heartbeats in trailing 24h, registration time):

```
uptime    = clamp01(count_24h / 288)
latency   = clamp01(1 − avgLatencyMs/300)
bandwidth = clamp01(avgBandwidthMbps/1000)
longevity = clamp01(ageDays/90)
score     = 100 × (0.4·uptime + 0.25·latency + 0.20·bandwidth + 0.15·longevity)
```

Constants are externalized in `application.yml` (`reputation.weights.*`) — tunable
without redeploying logic. Weights sum to 1.0; the "why" of each weight: uptime is
the property users feel most, longevity is deliberately small (15%) so it caps Sybil
advantage without dominating honest fast nodes.

Runs every 5 min (`reputation.recompute-interval-ms`). Every recompute writes a
`score_snapshots` row per non-retired node — this is the Merkle input stream.

### 5.4 Merkle tree construction

```
leaf = SHA256_hex("{nodeId}:{score}:{epochMilli}")
internal = SHA256_hex(left || right)     -- hex strings concatenated
odd leaf duplicated (Bitcoin-style)
```

Properties relied on: deterministic leaf encoding (anyone can recompute), odd-node
duplication (standard, simple proofs). Anchoring every 15 min
(`reputation.anchor-interval-ms`), window starts where the previous anchor ended —
no snapshot is ever skipped or double-counted.

## 6. Frontend Structure

```
src/
├── main.jsx          router bootstrap
├── App.jsx           header, wallet connect flow, routes
├── api.js            fetch wrapper, JWT storage
├── wallet.js         @noble/ed25519 demo wallet (keygen, signMessage)
├── styles.css        dark theme, single file
└── pages/
    ├── Dashboard.jsx     network stats, anchor banner, sortable node table
    ├── NodeDetail.jsx    node metadata + SVG sparkline of score history
    └── RegisterNode.jsx  operator form; generates per-node keypair client-side
```

Design decisions:

- **No chart library** — the sparkline is 20 lines of SVG. One less dependency to
  audit in a security-sensitive project.
- **`@noble/ed25519`** is the audit-flagship library in the JS crypto ecosystem
  (Paul Miller / paulmillr), the same family of libraries used by major wallets.
- Demo wallet lives in `localStorage`; production swaps `wallet.js` internals for
  the Petra/Phantom window-injected provider without touching callers.

## 7. Node Agent (`node-agent/agent.py`)

~120 lines, stdlib + `cryptography` + `requests`:

- Key management: raw 32-byte Ed25519 private key in a 0600 file; created on first
  run, printed public key once for registration.
- Sequence durability: counter persisted to `node.seq` **only after** a 2xx — on
  rejection or network failure the sequence is retried unchanged, so a restart never
  causes a replay rejection or a gap.
- Metrics collection is isolated in `collect_metrics()` — the single seam where
  real `wg show` parsing plugs in.

## 8. Testing

| Test | What it proves |
|---|---|
| `SignatureVerifierTest.verifiesValidEd25519Signature` | end-to-end: JDK-generated keypair → sign → raw-key verification round trip |
| `rejectsTamperedMessage` | tampered message, garbage signature, malformed key all fail closed |
| `derivesDeterministicWalletAddress` | stable address derivation |
| `MerkleAnchorServiceTest` (4 tests) | single-leaf edge case, sensitivity to leaf content, odd-count handling, determinism |

Coverage intentionally concentrates on the two components where a bug is a security
hole rather than a UI glitch. Controller/service layer testing with MockMvc is the
next increment.

## 9. Configuration Reference

| Env var | Default | Purpose |
|---|---|---|
| `JWT_SECRET` | dev value | **must** override in prod, ≥32 bytes |
| `DB_URL` / `DB_USER` / `DB_PASSWORD` / `DB_DRIVER` | H2 in-memory | Postgres in compose/prod |
| `CORS_ORIGINS` | localhost | comma-separated frontend origins |
| `PORT` | 8080 | Render-style platform port injection |
| `SPRING_PROFILES_ACTIVE` | — | `prod` disables demo data seeding |
| `reputation.*` | see application.yml | weights and intervals |
