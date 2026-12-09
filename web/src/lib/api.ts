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

export interface ServerInfo {
  fingerprint: string
  port: number
  status: string
}

export interface Settings {
  themeMode: string
  backgroundType: string
  reduceMotion: boolean
  reduceTransparency: boolean
  glassPreset: string
}

export interface BookmarkPatch {
  title?: string
  notes?: string
  important?: boolean
  tags?: string[]
}

let csrf = ''

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers)
  if (options.method && options.method !== 'GET') headers.set('X-CSRF-Token', csrf)
  const res = await fetch(path, { ...options, headers: headers as any, credentials: 'same-origin' })
  if (!res.ok) throw new Error(`HTTP ${res.status}`)
  return res.json()
}

export async function fetchInfo(): Promise<ServerInfo | null> {
  try { return await request<ServerInfo>('/api/v1/info') } catch { return null }
}

export async function fetchCsrf(): Promise<string> {
  const r = await request<{ csrf: string }>('/auth/csrf')
  csrf = r.csrf
  return csrf
}

/** True when an existing SID cookie still authenticates. */
export async function restoreSession(): Promise<boolean> {
  try { await fetchCsrf(); return true } catch { csrf = ''; return false }
}

export async function pair(pin: string): Promise<boolean> {
  try {
    const r = await fetch('/auth/pin', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ pin }),
      credentials: 'same-origin',
    })
    if (!r.ok) return false
    await fetchCsrf()
    return true
  } catch { return false }
}

/** Asks the phone for access; the phone user approves with device unlock. */
export async function pairWithDevice(): Promise<boolean> {
  try {
    const r = await fetch('/auth/pair', { method: 'POST', credentials: 'same-origin' })
    if (!r.ok) return false
    await fetchCsrf()
    return true
  } catch { return false }
}

export async function fetchBookmarks(params: Record<string, string> = {}): Promise<Bookmark[]> {
  const q = new URLSearchParams(params).toString()
  return request<Bookmark[]>(`/bookmarks${q ? `?${q}` : ''}`)
}

export async function fetchSettings(): Promise<Settings> {
  return request<Settings>('/settings/appearance')
}

export async function addLink(url: string, isPrivate = false): Promise<boolean> {
  try {
    const res = await fetch('/bookmarks', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': csrf },
      body: JSON.stringify({ url, private: isPrivate }),
      credentials: 'same-origin',
    })
    return res.ok
  } catch { return false }
}

export async function updateBookmark(id: number, patch: BookmarkPatch): Promise<boolean> {
  try {
    const res = await fetch(`/bookmarks/${id}`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': csrf },
      body: JSON.stringify(patch),
      credentials: 'same-origin',
    })
    return res.ok
  } catch { return false }
}

export async function archiveBookmark(id: number): Promise<boolean> {
  try {
    const res = await fetch(`/bookmarks/${id}`, {
      method: 'DELETE',
      headers: { 'X-CSRF-Token': csrf },
      credentials: 'same-origin',
    })
    return res.ok
  } catch { return false }
}

export async function restoreBookmark(id: number): Promise<boolean> {
  try {
    const res = await fetch(`/bookmarks/${id}/restore`, {
      method: 'POST',
      headers: { 'X-CSRF-Token': csrf },
      credentials: 'same-origin',
    })
    return res.ok
  } catch { return false }
}

export async function logout(): Promise<void> {
  try { await fetch('/auth/logout', { method: 'POST', headers: { 'X-CSRF-Token': csrf }, credentials: 'same-origin' }) } catch {}
  csrf = ''
}
