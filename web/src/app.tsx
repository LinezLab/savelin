import { APP_NAME, fetchInfo, pair, fetchCsrf, fetchBookmarks, fetchSettings, addLink, logout } from './lib/api'
import type { Bookmark, ServerInfo, Settings } from './lib/api'
import { useEffect, useRef, useState } from 'preact/hooks'
import { Grid } from './components/Grid'
import { Details } from './components/Details'
import { PairScreen } from './components/PairScreen'
import { Toolbar } from './components/Toolbar'

type View = 'library' | 'trash'

export function App() {
  const [info, setInfo] = useState<ServerInfo | null>(null)
  const [paired, setPaired] = useState(false)
  const [bookmarks, setBookmarks] = useState<Bookmark[]>([])
  const [settings, setSettings] = useState<Settings | null>(null)
  const [query, setQuery] = useState('')
  const [importantOnly, setImportantOnly] = useState(false)
  const [view, setView] = useState<View>('library')
  const [selected, setSelected] = useState<Bookmark | null>(null)
  const [effects, setEffects] = useState<'FULL' | 'LIGHT' | 'OFF'>('FULL')
  const [status, setStatus] = useState('Connecting…')
  const searchRef = useRef<HTMLInputElement>(null)

  const refresh = async () => {
    try {
      const params: Record<string, string> = { q: query, archived: String(view === 'trash') }
      if (importantOnly) params.important = 'true'
      const items = await fetchBookmarks(params)
      setBookmarks(items)
      setStatus(`${items.length} items`)
    } catch (error) {
      if (error instanceof Error && error.message === 'HTTP 401') {
        setPaired(false)
        setStatus('Pairing required')
        return
      }
      setStatus('Connection lost — retrying…')
    }
  }

  useEffect(() => {
    let active = true
    fetchInfo().then(async (serverInfo) => {
      if (!active) return
      setInfo(serverInfo)
      if (!serverInfo) { setStatus('Waiting for phone…'); return }
      try {
        await fetchCsrf() // Cookie-backed check restores a still-valid session after reload.
        const currentSettings = await fetchSettings()
        if (!active) return
        setSettings(currentSettings)
        setPaired(true)
      } catch {
        if (active) { setPaired(false); setStatus('Pairing required') }
      }
    })
    return () => { active = false }
  }, [])

  useEffect(() => { if (paired) void refresh() }, [paired, query, importantOnly, view])

  useEffect(() => {
    if (!paired) return
    const poll = window.setInterval(() => { if (document.visibilityState === 'visible') void refresh() }, 15_000)
    return () => window.clearInterval(poll)
  }, [paired, query, importantOnly, view])

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if (event.key === '/' && document.activeElement !== searchRef.current) { event.preventDefault(); searchRef.current?.focus(); return }
      if (event.key === 'Escape') { setSelected(null); return }
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'v') {
        navigator.clipboard?.readText().then((text) => { if (text && /^https?:\/\//.test(text.trim())) void addLink(text.trim()).then(refresh) }).catch(() => {})
      }
      if ((event.key === 'j' || event.key === 'k') && !selected && bookmarks.length > 0) {
        const next = event.key === 'j' ? 0 : Math.max(0, bookmarks.length - 1)
        setSelected(bookmarks[next] ?? null)
      }
      if (event.key === 'Enter' && !selected && bookmarks[0]) setSelected(bookmarks[0])
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [bookmarks, selected])

  const onDrop = (event: DragEvent) => {
    event.preventDefault()
    const url = event.dataTransfer?.getData('text/uri-list') || event.dataTransfer?.getData('text/plain') || ''
    if (/^https?:\/\//.test(url.trim())) void addLink(url.trim()).then(refresh)
  }

  if (!paired) return <PairScreen info={info} onPaired={async (pin) => {
    const success = await pair(pin)
    if (!success) return false
    try {
      await fetchCsrf()
      setSettings(await fetchSettings())
      setPaired(true)
      return true
    } catch { return false }
  }} />

  return (
    <div class={`app-shell effects-${effects.toLowerCase()}`} onDragOver={(event) => event.preventDefault()} onDrop={onDrop as any}>
      <Toolbar name={APP_NAME} query={query} onQuery={setQuery} searchRef={searchRef}
        importantOnly={importantOnly} onImportant={() => setImportantOnly(!importantOnly)}
        view={view} onView={setView} effects={effects} onEffects={setEffects} status={status}
        onAdd={(url) => { void addLink(url).then(refresh) }} onLogout={() => { void logout().then(() => { setPaired(false); location.reload() }) }} />
      {settings && <div class="ambient" data-preset={settings.backgroundType} data-theme={settings.themeMode} />}
      <Grid items={bookmarks} onSelect={setSelected} />
      {selected && <Details item={selected} onClose={() => setSelected(null)} onChanged={() => { void refresh() }} />}
    </div>
  )
}
