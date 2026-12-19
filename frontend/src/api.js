const BASE = import.meta.env.VITE_API_URL || ''

export function getToken() {
  return localStorage.getItem('jwt')
}

export function setSession(token, walletAddress) {
  localStorage.setItem('jwt', token)
  localStorage.setItem('walletAddress', walletAddress)
}

export function clearSession() {
  localStorage.removeItem('jwt')
  localStorage.removeItem('walletAddress')
}

async function request(path, options = {}) {
  const headers = { 'Content-Type': 'application/json', ...(options.headers || {}) }
  const token = getToken()
  if (token) headers.Authorization = `Bearer ${token}`
  const res = await fetch(`${BASE}${path}`, { ...options, headers })
  if (!res.ok) {
    const body = await res.json().catch(() => ({}))
    throw new Error(body.error || `Request failed: ${res.status}`)
  }
  return res.json()
}

export const api = {
  requestNonce: (publicKey) =>
    request('/api/auth/nonce', { method: 'POST', body: JSON.stringify({ publicKey }) }),
  verifySignature: (publicKey, signature) =>
    request('/api/auth/verify', { method: 'POST', body: JSON.stringify({ publicKey, signature }) }),
  listNodes: () => request('/api/nodes'),
  leaderboard: () => request('/api/nodes/leaderboard'),
  getNode: (id) => request(`/api/nodes/${id}`),
  registerNode: (payload) =>
    request('/api/nodes/register', { method: 'POST', body: JSON.stringify(payload) }),
  retireNode: (id) => request(`/api/nodes/${id}/retire`, { method: 'POST' }),
  networkStats: () => request('/api/stats/network'),
  scoreHistory: (nodeId) => request(`/api/reputation/nodes/${nodeId}/history`),
  latestAnchor: () => request('/api/reputation/anchors/latest'),
}
