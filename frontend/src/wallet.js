import * as ed from '@noble/ed25519'
import { sha512 } from '@noble/hashes/sha512'

ed.etc.sha512Sync = (...messages) =>
    sha512(ed.etc.concatBytes(...messages))
// Browser-side Ed25519 wallet. In production this is replaced by a real wallet
// extension (Petra for Aptos, Phantom for Solana) — the server never sees the
// private key either way. This demo wallet shows the same cryptographic flow.

const hexToBytes = (hex) => Uint8Array.from(hex.match(/.{2}/g).map((b) => parseInt(b, 16)))
const bytesToHex = (bytes) => Array.from(bytes).map((b) => b.toString(16).padStart(2, '0')).join('')

export function generateWallet() {
  const privateKey = ed.utils.randomPrivateKey()
  const publicKey = ed.getPublicKey(privateKey)
  const wallet = { privateKey: bytesToHex(privateKey), publicKey: bytesToHex(publicKey) }
  localStorage.setItem('demoWallet', JSON.stringify(wallet))
  return wallet
}

export function loadWallet() {
  const stored = localStorage.getItem('demoWallet')
  return stored ? JSON.parse(stored) : null
}

export async function signMessage(wallet, message) {
  const msgBytes = new TextEncoder().encode(message)
  const signature = await ed.signAsync(msgBytes, hexToBytes(wallet.privateKey))
  return bytesToHex(signature)
}
