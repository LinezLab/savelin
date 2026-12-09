import { useState } from 'preact/hooks'
import type { ServerInfo } from '../lib/api'

interface Props { info: ServerInfo | null; onApprove: () => Promise<boolean> }

export function PairScreen({ info, onApprove }: Props) {
  const [state, setState] = useState<'idle' | 'waiting' | 'error'>('idle')
  const approve = async () => {
    setState('waiting')
    const ok = await onApprove()
    setState(ok ? 'idle' : 'error')
  }
  return (
    <div class="app-root">
      <div class="pair-card">
        <h1>Sonil</h1>
        <p class="status">Approve this browser on your phone to continue.</p>
        {state === 'waiting'
          ? <p class="status">Waiting for approval… unlock your phone to allow it.</p>
          : <button class="btn primary" onClick={approve}>Approve on phone</button>}
        {state === 'error' && <p class="error">Not approved (or timed out). Try again.</p>}
        {info && <p class="fingerprint">Cert: {info.fingerprint.slice(0, 16)}…</p>}
      </div>
    </div>
  )
}
