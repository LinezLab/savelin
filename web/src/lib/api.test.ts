import { afterEach, describe, expect, it, vi } from 'vitest'
import { APP_NAME, addLink, archiveBookmark, fetchBookmarks, fetchCsrf, fetchInfo, logout, pair, restoreBookmark, updateBookmark } from './api'

const jsonResponse = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })

afterEach(() => { vi.unstubAllGlobals(); vi.restoreAllMocks() })

describe('offline web companion API workflows', () => {
  it('keeps the stable app name and handles unreachable info', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new Error('offline')))
    expect(APP_NAME).toBe('Sonil')
    expect(await fetchInfo()).toBeNull()
  })

  it('restores a browser session by fetching CSRF with same-origin credentials', async () => {
    const fetch = vi.fn().mockResolvedValue(jsonResponse({ csrf: 'session-csrf' }))
    vi.stubGlobal('fetch', fetch)
    await expect(fetchCsrf()).resolves.toBe('session-csrf')
    expect(fetch).toHaveBeenCalledWith('/auth/csrf', expect.objectContaining({ credentials: 'same-origin' }))
  })

  it('pairs without requiring a pre-existing CSRF token and keeps the SID cookie browser-managed', async () => {
    const fetch = vi.fn().mockResolvedValue(new Response(null, { status: 200 }))
    vi.stubGlobal('fetch', fetch)
    expect(await pair('123456')).toBe(true)
    expect(fetch).toHaveBeenCalledWith('/auth/pin', expect.objectContaining({ credentials: 'same-origin', body: JSON.stringify({ pin: '123456' }) }))
  })

  it('reports a denied pairing attempt', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(null, { status: 403 })))
    expect(await pair('000000')).toBe(false)
  })

  it('requests archived records explicitly when the caller selects Trash', async () => {
    const fetch = vi.fn().mockResolvedValue(jsonResponse([]))
    vi.stubGlobal('fetch', fetch)
    await fetchBookmarks({ archived: 'true' })
    expect(fetch.mock.calls[0][0]).toBe('/bookmarks?archived=true')
  })

  it('adds bookmark using a CSRF-protected POST', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(jsonResponse({ csrf: 'csrf-token' })).mockResolvedValueOnce(jsonResponse({ ok: true }))
    vi.stubGlobal('fetch', fetch)
    await fetchCsrf()
    expect(await addLink('https://example.com')).toBe(true)
    expect(fetch.mock.calls[1][0]).toBe('/bookmarks')
    expect(fetch.mock.calls[1][1]).toMatchObject({ method: 'POST', credentials: 'same-origin', body: JSON.stringify({ url: 'https://example.com' }) })
    expect(new Headers(fetch.mock.calls[1][1].headers).get('X-CSRF-Token')).toBe('csrf-token')
  })

  it('edits fields, archives and restores at the documented routes', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(jsonResponse({ csrf: 'csrf-token' }))
      .mockResolvedValueOnce(jsonResponse({ ok: true })).mockResolvedValueOnce(jsonResponse({ ok: true })).mockResolvedValueOnce(jsonResponse({ ok: true }))
    vi.stubGlobal('fetch', fetch)
    await fetchCsrf()
    expect(await updateBookmark(42, { title: 'Title', notes: 'Note', tags: ['tag'], important: true })).toBe(true)
    expect(await archiveBookmark(42)).toBe(true)
    expect(await restoreBookmark(42)).toBe(true)
    expect(fetch.mock.calls.slice(1).map(([url, options]) => [url, options?.method])).toEqual([
      ['/bookmarks/42', 'PATCH'], ['/bookmarks/42', 'DELETE'], ['/bookmarks/42/restore', 'POST'],
    ])
  })

  it('logs out with CSRF and same-origin credentials', async () => {
    const fetch = vi.fn().mockResolvedValueOnce(jsonResponse({ csrf: 'csrf-token' })).mockResolvedValueOnce(jsonResponse({ ok: true }))
    vi.stubGlobal('fetch', fetch)
    await fetchCsrf()
    await logout()
    expect(fetch.mock.calls[1][1]).toMatchObject({ method: 'POST', credentials: 'same-origin' })
    expect(new Headers(fetch.mock.calls[1][1].headers).get('X-CSRF-Token')).toBe('csrf-token')
  })
})
