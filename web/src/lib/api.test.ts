import { afterEach, describe, expect, it, vi } from 'vitest'
import {
  APP_NAME,
  addLink,
  archiveBookmark,
  fetchBookmarks,
  pair,
  restoreBookmark,
  restoreSession,
  updateBookmark,
} from './api'

function jsonResponse(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

afterEach(() => {
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

describe('offline web companion API', () => {
  it('has a stable app name', () => {
    expect(APP_NAME).toBe('Sonil')
  })

  it('restores an existing session', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => jsonResponse({ csrf: 'csrf-1' })))
    expect(await restoreSession()).toBe(true)
  })

  it('treats 401 as unpaired', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('', { status: 401 })))
    expect(await restoreSession()).toBe(false)
  })

  it('pairs with the PIN then fetches CSRF', async () => {
    const calls: string[] = []
    vi.stubGlobal('fetch', vi.fn(async (url: any) => {
      calls.push(String(url))
      if (String(url) === '/auth/pin') return new Response('{"csrf":"c"}', { status: 200 })
      return jsonResponse({ csrf: 'c' })
    }))
    expect(await pair('123456')).toBe(true)
    expect(calls).toContain('/auth/pin')
    expect(calls).toContain('/auth/csrf')
  })

  it('requests the archived view from the server', async () => {
    let requested = ''
    vi.stubGlobal('fetch', vi.fn(async (url: any) => {
      requested = String(url)
      return jsonResponse([])
    }))
    await fetchBookmarks({ archived: 'true' })
    expect(requested).toContain('archived=true')
  })

  it('sends the expected mutation methods and paths', async () => {
    const calls: Array<{ url: string; method: string }> = []
    vi.stubGlobal('fetch', vi.fn(async (url: any, init: any) => {
      calls.push({ url: String(url), method: init?.method ?? 'GET' })
      return new Response('{"ok":true}', { status: 200 })
    }))
    await updateBookmark(7, { title: 'x' })
    await archiveBookmark(7)
    await restoreBookmark(7)
    await addLink('https://example.com')
    expect(calls).toContainEqual({ url: '/bookmarks/7', method: 'PATCH' })
    expect(calls).toContainEqual({ url: '/bookmarks/7', method: 'DELETE' })
    expect(calls).toContainEqual({ url: '/bookmarks/7/restore', method: 'POST' })
    expect(calls).toContainEqual({ url: '/bookmarks', method: 'POST' })
  })
})
