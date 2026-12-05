export const APP_NAME = 'Sonil'

export interface Bookmark {
  id: number
  url: string
  title: string
  description: string
  siteName: string
  platform: string
  author: string
  caption: string
  notes: string
  tags: string[]
  important: boolean
  archived: boolean
  imageWidth: number
  imageHeight: number
  likesText: string
  commentsText: string
  postedAt: string
  createdAt: number
}

export interface ServerInfo { fingerprint: string; port: number; status: string }
export interface Settings {
  themeMode: string
  backgroundType: string
  reduceMotion: boolean
  reduceTransparency: boolean
  glassPreset: string
}

let csrf = ''

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  const method = (options.method ?? 'GET').toUpperCase()
  if (method !== 'GET' && method !== 'HEAD') headers.set('X-CSRF-Token', csrf)
  const response = await fetch(path, { ...options, method, headers, credentials: 'same-origin' })
  if (!response.ok) throw new Error(`HTTP ${response.status}`)
  if (response.status === 204) return undefined as T
  return response.json() as Promise<T>
}

export async function fetchInfo(): Promise<ServerInfo | null> {
  try { return await request<ServerInfo>('/api/v1/info') } catch { return null }
}

export async function pair(pin: string): Promise<boolean> {
  try {
    const response = await fetch('/auth/pin', {
      method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ pin }), credentials: 'same-origin',
    })
    return response.ok
  } catch { return false }
}

export async function fetchCsrf(): Promise<string> {
  csrf = (await request<{ csrf: string }>('/auth/csrf')).csrf
  return csrf
}

export async function fetchBookmarks(params: Record<string, string> = {}): Promise<Bookmark[]> {
  const query = new URLSearchParams(params).toString()
  return request<Bookmark[]>(`/bookmarks${query ? `?${query}` : ''}`)
}

export async function fetchSettings(): Promise<Settings> {
  return request<Settings>('/settings/appearance')
}

export async function addLink(url: string): Promise<boolean> {
  try {
    const response = await request<{ ok: boolean }>('/bookmarks', {
      method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ url }),
    })
    return response.ok
  } catch { return false }
}

export async function updateBookmark(id: number, patch: { title?: string; notes?: string; tags?: string[]; important?: boolean }): Promise<boolean> {
  try {
    const response = await request<{ ok: boolean }>(`/bookmarks/${id}`, {
      method: 'PATCH', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(patch),
    })
    return response.ok
  } catch { return false }
}

export async function archiveBookmark(id: number): Promise<boolean> {
  try { return (await request<{ ok: boolean }>(`/bookmarks/${id}`, { method: 'DELETE' })).ok } catch { return false }
}

export async function restoreBookmark(id: number): Promise<boolean> {
  try { return (await request<{ ok: boolean }>(`/bookmarks/${id}/restore`, { method: 'POST' })).ok } catch { return false }
}

export async function logout(): Promise<void> {
  try { await request<{ ok: boolean }>('/auth/logout', { method: 'POST' }) } catch {}
  csrf = ''
}
