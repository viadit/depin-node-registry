import { useEffect, useState } from 'react'
import { useParams } from 'react-router-dom'
import { api } from '../api'

function Sparkline({ points }) {
  if (!points.length) return <p>No score history yet — snapshots are taken every 5 minutes.</p>
  const w = 600, h = 120, pad = 10
  const scores = points.map((p) => p.score)
  const min = Math.min(...scores), max = Math.max(...scores)
  const range = max - min || 1
  const coords = points.map((p, i) => {
    const x = pad + (i / Math.max(1, points.length - 1)) * (w - 2 * pad)
    const y = h - pad - ((p.score - min) / range) * (h - 2 * pad)
    return `${x},${y}`
  })
  return (
    <svg viewBox={`0 0 ${w} ${h}`} className="sparkline">
      <polyline points={coords.join(' ')} fill="none" stroke="#38bdf8" strokeWidth="2" />
    </svg>
  )
}

export default function NodeDetail() {
  const { id } = useParams()
  const [node, setNode] = useState(null)
  const [history, setHistory] = useState([])

  useEffect(() => {
    api.getNode(id).then(setNode).catch(() => {})
    api.scoreHistory(id).then((h) => setHistory([...h].reverse())).catch(() => {})
  }, [id])

  if (!node) return <p>Loading…</p>

  return (
    <div className="detail">
      <h2><code>{node.wireguardEndpoint}</code></h2>
      <div className="kv">
        <span>Owner wallet</span><code>{node.ownerWallet}</code>
        <span>Node public key</span><code>{node.nodePublicKey.slice(0, 32)}…</code>
        <span>Region</span><b>{node.region}</b>
        <span>ISP</span><b>{node.isp || '—'}</b>
        <span>Status</span><b>{node.status}</b>
        <span>Reputation</span><b>{node.reputationScore.toFixed(2)} / 100</b>
        <span>Avg latency</span><b>{node.avgLatencyMs.toFixed(1)} ms</b>
        <span>Avg bandwidth</span><b>{node.avgBandwidthMbps.toFixed(1)} Mbps</b>
        <span>Registered</span><b>{new Date(node.registeredAt).toLocaleDateString()}</b>
      </div>
      <h3>Reputation history</h3>
      <Sparkline points={history.slice(-60)} />
    </div>
  )
}
