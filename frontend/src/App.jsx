import { useEffect, useState } from 'react'
import { Link, Route, Routes, useNavigate } from 'react-router-dom'
import { api, setSession, clearSession, getToken } from './api'
import { generateWallet, loadWallet, signMessage } from './wallet'
import Dashboard from './pages/Dashboard'
import NodeDetail from './pages/NodeDetail'
import RegisterNode from './pages/RegisterNode'

export default function App() {
  const [wallet, setWallet] = useState(loadWallet())
  const [walletAddress, setWalletAddress] = useState(localStorage.getItem('walletAddress'))
  const [error, setError] = useState(null)
  const navigate = useNavigate()

  async function login() {
    setError(null)
    try {
      let w = wallet || generateWallet()
      setWallet(w)
      const { message } = await api.requestNonce(w.publicKey)
      const signature = await signMessage(w, message)
      const result = await api.verifySignature(w.publicKey, signature)
      setSession(result.token, result.walletAddress)
      setWalletAddress(result.walletAddress)
    } catch (e) {
      setError(e.message)
    }
  }

  function logout() {
    clearSession()
    setWalletAddress(null)
    navigate('/')
  }

  return (
    <div className="app">
      <header className="header">
        <Link to="/" className="brand">DePIN Node Registry</Link>
        <nav>
          <Link to="/">Dashboard</Link>
          {walletAddress && <Link to="/register">Register Node</Link>}
        </nav>
        <div className="auth">
          {walletAddress ? (
            <>
              <span className="wallet" title={walletAddress}>
                {walletAddress.slice(0, 8)}…{walletAddress.slice(-4)}
              </span>
              <button onClick={logout}>Disconnect</button>
            </>
          ) : (
            <button className="primary" onClick={login}>Connect Wallet</button>
          )}
        </div>
      </header>
      {error && <div className="error">{error}</div>}
      <main>
        <Routes>
          <Route path="/" element={<Dashboard />} />
          <Route path="/nodes/:id" element={<NodeDetail />} />
          <Route path="/register" element={<RegisterNode wallet={wallet} />} />
        </Routes>
      </main>
      <footer>
        Signed telemetry · Merkle-anchored reputation · Open registry
      </footer>
    </div>
  )
}
