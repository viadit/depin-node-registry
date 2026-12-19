import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { api } from '../api'

function formatBytes(bytes) {
  if (bytes > 1e12) return (bytes / 1e12).toFixed(1) + ' TB'
  if (bytes > 1e9) return (bytes / 1e9).toFixed(1) + ' GB'
  return (bytes / 1e6).toFixed(1) + ' MB'
}

function StatusBadge({ status }) {
  return <span className={`badge ${status.toLowerCase()}`}>{status}</span>
}

function ScoreBar({ score }) {
  const pct = Math.min(100, Math.max(0, score))
  const color = pct > 70 ? '#22c55e' : pct > 40 ? '#eab308' : '#ef4444'
  return (
    <div className="scorebar">
      <div className="scorefill" style={{ width: `${pct}%`, background: color }} />
      <span>{score.toFixed(1)}</span>
    </div>
  )
}

export default function Dashboard() {
  const [stats, setStats] = useState(null)
  const [nodes, setNodes] = useState([])
  const [anchor, setAnchor] = useState(null)

  useEffect(() => {
    const load = () => {
      api.networkStats().then(setStats).catch(() => {})
      api.listNodes().then(setNodes).catch(() => {})
      api.latestAnchor().then(setAnchor).catch(() => {})
    }
    load()
    const timer = setInterval(load, 15000)
    return () => clearInterval(timer)
  }, [])

  const sorted = [...nodes].sort((a, b) => b.reputationScore - a.reputationScore)

  return (
    <div>
      {stats && (
        <div className="statgrid">
          <div className="stat"><b>{stats.activeNodes}</b><span>active nodes</span></div>
          <div className="stat"><b>{stats.totalPeers}</b><span>connected peers</span></div>
          <div className="stat"><b>{formatBytes(stats.totalBytesServed)}</b><span>traffic served</span></div>
          <div className="stat"><b>{stats.regions.length}</b><span>regions</span></div>
          <div className="stat"><b>{stats.avgReputation.toFixed(1)}</b><span>avg reputation</span></div>
        </div>
      )}

      {anchor?.merkleRoot && (
        <div className="anchor">
          Latest reputation anchor — Merkle root <code>{anchor.merkleRoot.slice(0, 24)}…</code>
          {' '}over {anchor.leafCount} score snapshots
        </div>
      )}

      <table className="nodetable">
        <thead>
          <tr>
            <th>Node</th><th>Region</th><th>Status</th><th>Latency</th>
            <th>Bandwidth</th><th>Peers</th><th>Reputation</th>
          </tr>
        </thead>
        <tbody>
          {sorted.map((n) => (
            <tr key={n.id}>
              <td><Link to={`/nodes/${n.id}`}><code>{n.wireguardEndpoint}</code></Link></td>
              <td>{n.region}</td>
              <td><StatusBadge status={n.status} /></td>
              <td>{n.avgLatencyMs.toFixed(0)} ms</td>
              <td>{n.avgBandwidthMbps.toFixed(0)} Mbps</td>
              <td>{n.activePeers}</td>
              <td><ScoreBar score={n.reputationScore} /></td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}
