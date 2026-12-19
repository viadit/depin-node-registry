# DePIN VPN Node Registry & Reputation Service

A trust-minimized registry for decentralized VPN networks. Nodes report signed
telemetry, the network computes verifiable reputation scores, and score history is
anchored with Merkle proofs — so no single party (including the registry operator)
can fake who is trustworthy.

Inspired by the architecture of decentralized VPN / DePIN projects like Erebrus.

**[Design docs: HLD](docs/HLD.md) · [LLD](docs/LLD.md)**

## What it demonstrates

- **Sign-in-with-wallet** — Ed25519 challenge-response auth, no passwords (Aptos/Solana style)
- **Self-authenticating telemetry** — every heartbeat signed by the node key, replay-protected with monotonic sequences
- **Verifiable reputation** — weighted scoring (uptime/latency/bandwidth/longevity) recomputed from immutable signed evidence
- **Merkle anchoring** — score windows committed to a single root hash, ready for on-chain submission
- **Full-stack delivery** — Spring Boot + PostgreSQL backend, React SPA, Python node agent, Docker deployment, CI

## Architecture at a glance

```
VPN node agent ──signed heartbeats──► Spring Boot API ──► PostgreSQL
Operator wallet ──signature login──►        │
React SPA ◄──── public reads ────────┘      ├─ Reputation engine (5 min)
                                            └─ Merkle anchorer (15 min) ─► chain*
                                            * tx submission is the documented extension
```

## Quick start

### Docker (everything, one command)

```bash
docker compose up --build
# frontend: http://localhost  ·  backend: http://localhost:8080
```

### Local development

Backend (Java 17 + Maven):

```bash
cd backend && mvn spring-boot:run
```

Frontend (Node 18+):

```bash
cd frontend && npm install && npm run dev   # http://localhost:5173
```

Tests:

```bash
cd backend && mvn test
```

### End-to-end demo in 2 minutes

1. Open the dashboard — seeded demo nodes appear (dev mode).
2. Click **Connect Wallet** — the browser generates an Ed25519 demo wallet, signs the
   server challenge, and receives a JWT. Watch `POST /api/auth/verify` in dev tools.
3. **Register Node** — a fresh keypair for the node is generated in the browser; save
   the private key it shows.
4. Run the agent against your new node:

```bash
pip install cryptography requests
python node-agent/agent.py --node-id <ID> --registry http://localhost:8080
```

5. Within minutes: heartbeats flow in, the node detail page accumulates score history,
   and the Merkle anchor banner updates on the dashboard.

## Deploying to the internet (free tier)

### Render

1. Push this repo to your GitHub.
2. New → Blueprint → point at the repo; `render.yaml` provisions backend + frontend + Postgres.
3. Set `JWT_SECRET` in the Render dashboard (any random 64-char string).

### Any VM (e.g. AWS EC2 free tier)

```bash
git clone <your-repo> && cd depin-node-registry
docker compose up -d --build
```

## Project layout

```
backend/      Spring Boot API, reputation engine, Merkle anchorer
frontend/     React SPA (dashboard, operator console, wallet auth)
node-agent/   Python daemon that signs and ships telemetry from a VPN server
docs/         HLD.md, LLD.md
docker-compose.yml, render.yaml, .github/workflows/ci.yml
```

## Security notes

- `JWT_SECRET` defaults are for development only.
- Demo data seeding is disabled when `SPRING_PROFILES_ACTIVE=prod`.
- The demo browser wallet is a teaching artifact; production swaps in Petra/Phantom
  (see `frontend/src/wallet.js` — callers don't change).
