#!/usr/bin/env python3
"""
DePIN node agent — runs on a VPN server alongside WireGuard.

Generates/loads the node's Ed25519 keypair, then reports signed telemetry
to the registry every HEARTBEAT_INTERVAL seconds. The signature proves the
telemetry came from the node that owns the registered public key, and the
monotonic sequence number prevents replay.

Usage:
    pip install cryptography requests
    python agent.py --registry https://registry.example.com --node-id 7 --key-file node.key

In production the latency/bandwidth/peer metrics would be read from WireGuard
(`wg show`) and passive probes; here they are simulated so the end-to-end flow
can be demoed on any machine.
"""

import argparse
import base64
import json
import os
import random
import time

import requests
from cryptography.hazmat.primitives.asymmetric.ed25519 import Ed25519PrivateKey
from cryptography.hazmat.primitives import serialization

HEARTBEAT_INTERVAL = 60  # use 300 (5 min) in production


def load_or_create_key(path):
    if os.path.exists(path):
        with open(path, "rb") as f:
            return Ed25519PrivateKey.from_private_bytes(f.read())
    key = Ed25519PrivateKey.generate()
    with open(path, "wb") as f:
        f.write(key.private_bytes(
            serialization.Encoding.Raw,
            serialization.PrivateFormat.Raw,
            serialization.NoEncryption(),
        ))
    os.chmod(path, 0o600)
    return key


def public_key_hex(key):
    return key.public_key().public_bytes(
        serialization.Encoding.Raw, serialization.PublicFormat.Raw
    ).hex()


def canonical_payload(node_id, sequence, ts_ms, latency, bandwidth, bytes_served, peers):
    return f"heartbeat|{node_id}|{sequence}|{ts_ms}|{latency}|{bandwidth}|{bytes_served}|{peers}"


def collect_metrics():
    """Simulated metrics — replace with `wg show` parsing for a real deployment."""
    return {
        "latencyMs": round(random.uniform(15, 120), 1),
        "bandwidthMbps": round(random.uniform(200, 900), 1),
        "bytesServedSinceLast": random.randint(10_000_000, 500_000_000),
        "activePeers": random.randint(3, 35),
    }


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--registry", default="http://localhost:8080")
    parser.add_argument("--node-id", type=int, required=True)
    parser.add_argument("--key-file", default="node.key")
    parser.add_argument("--sequence-file", default="node.seq")
    args = parser.parse_args()

    key = load_or_create_key(args.key_file)
    print(f"node public key: {public_key_hex(key)}")
    print("(register this key before starting heartbeats)")

    seq = 0
    if os.path.exists(args.sequence_file):
        seq = int(open(args.sequence_file).read().strip())

    while True:
        seq += 1
        metrics = collect_metrics()
        ts_ms = int(time.time() * 1000)
        payload = canonical_payload(
            args.node_id, seq, ts_ms,
            metrics["latencyMs"], metrics["bandwidthMbps"],
            metrics["bytesServedSinceLast"], metrics["activePeers"],
        )
        signature = key.sign(payload.encode()).hex()

        try:
            # Heartbeats are public-write per node key; the signature IS the auth.
            # Operator JWT is only needed for registration/retirement.
            resp = requests.post(
                f"{args.registry}/api/nodes/{args.node_id}/heartbeat",
                json={
                    "latencyMs": metrics["latencyMs"],
                    "bandwidthMbps": metrics["bandwidthMbps"],
                    "bytesServedSinceLast": metrics["bytesServedSinceLast"],
                    "activePeers": metrics["activePeers"],
                    "sequence": seq,
                    "nodeTimestampEpochMs": ts_ms,
                    "signature": signature,
                },
                timeout=10,
            )
            if resp.ok:
                open(args.sequence_file, "w").write(str(seq))
                print(f"[{time.strftime('%H:%M:%S')}] heartbeat seq={seq} accepted")
            else:
                seq -= 1  # retry same sequence next round
                print(f"[{time.strftime('%H:%M:%S')}] rejected: {resp.status_code} {resp.text[:120]}")
        except requests.RequestException as e:
            seq -= 1
            print(f"[{time.strftime('%H:%M:%S')}] registry unreachable: {e}")

        time.sleep(HEARTBEAT_INTERVAL)


if __name__ == "__main__":
    main()
