export const APP_NAME = 'Sonil'

/** The app version reported by the phone server; empty until fetched. */
export let serverVersion = ''

export interface ServerInfo {
  fingerprint: string
  port: number
  status: string
}

export async function fetchServerInfo(): Promise<ServerInfo | null> {
  try {
    const res = await fetch('/api/v1/info')
    if (!res.ok) return null
    return await res.json()
  } catch {
    return null
  }
}
