import { useState } from 'preact/hooks'
import type { ServerInfo } from '../lib/api'

interface Props { info: ServerInfo | null; onPaired: (pin: string) => Promise<boolean> }

export function PairScreen({ info, onPaired }: Props) {
  const [pin, setPin] = useState('')
  const [error, setError] = useState('')
  const submit = async () => {
    const ok = await onPaired(pin)
    if (!ok) setError('Wrong PIN or not approved on the phone.')
  }
  return (
    <div class="app-root">
      <form class="glass pair-card" onSubmit={(e) => { e.preventDefault(); submit() }}>
        <h1>Sonil</h1>
        <p class="status">Enter the 6-digit PIN shown on your phone.</p>
        <input class="pin" inputMode="numeric" maxLength={6} value={pin}
          onInput={(e) => setPin((e.target as HTMLInputElement).value)}
          aria-label="Pairing PIN" autofocus />
        {error && <p class="error">{error}</p>}
        {info && <p class="fingerprint">Cert: {info.fingerprint.slice(0, 16)}…</p>}
        <button class="chip primary" type="submit">Connect</button>
      </form>
    </div>
  )
}
