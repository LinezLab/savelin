import { useEffect, useState } from 'preact/hooks'
import { fetchServerInfo } from './lib/api'
import './styles/app.css'

export function App() {
  const [status, setStatus] = useState('Connecting…')

  useEffect(() => {
    fetchServerInfo().then((info) => {
      setStatus(info ? `Connected · ${info.status}` : 'Waiting for phone…')
    })
  }, [])

  return (
    <div class="app-root">
      <div class="glass status-card">
        <h1>Sonil</h1>
        <p class="status-text">{status}</p>
      </div>
    </div>
  )
}
