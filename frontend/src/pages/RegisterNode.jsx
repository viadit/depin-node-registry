import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { api } from '../api'
import { generateWallet } from '../wallet'

export default function RegisterNode({ wallet }) {
  const [endpoint, setEndpoint] = useState('')
  const [region, setRegion] = useState('ap-south-1')
  const [isp, setIsp] = useState('')
  const [error, setError] = useState(null)
  const navigate = useNavigate()

  async function submit(e) {
    e.preventDefault()
    setError(null)
    try {
      // Each node gets its own keypair, separate from the operator wallet —
      // nodes sign heartbeats autonomously without operator key exposure.
      const nodeKeys = generateWallet()
      await api.registerNode({
        nodePublicKey: nodeKeys.publicKey,
        wireguardEndpoint: endpoint,
        region,
        isp,
      })
      alert(
        'Node registered!\n\nSave the node private key on your VPN server ' +
        '(the node agent needs it to sign heartbeats):\n\n' + nodeKeys.privateKey
      )
      navigate('/')
    } catch (e2) {
      setError(e2.message)
    }
  }

  return (
    <form className="form" onSubmit={submit}>
      <h2>Register a VPN node</h2>
      <label>
        WireGuard endpoint (host:port)
        <input value={endpoint} onChange={(e) => setEndpoint(e.target.value)}
               placeholder="vpn-01.example.net:51820" required />
      </label>
      <label>
        Region
        <select value={region} onChange={(e) => setRegion(e.target.value)}>
          <option>ap-south-1</option><option>ap-southeast-1</option><option>ap-northeast-1</option>
          <option>eu-central-1</option><option>us-east-1</option><option>us-west-2</option>
        </select>
      </label>
      <label>
        ISP / hosting provider
        <input value={isp} onChange={(e) => setIsp(e.target.value)} placeholder="Hetzner" />
      </label>
      {error && <div className="error">{error}</div>}
      <button className="primary" type="submit">Register</button>
    </form>
  )
}
