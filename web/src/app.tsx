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
      const params: Record<string, string> = { q: query }
      if (importantOnly) params.important = 'true'
      if (view === 'trash') params.archived = 'true'
      const items = await fetchBookmarks(params)
      setBookmarks(items)
      setStatus(`${items.length} items`)
    } catch {
      setStatus('Connection lost — retrying…')
      setTimeout(refresh, 3000)
    }
  }

  useEffect(() => {
    fetchInfo().then(async (i) => {
      setInfo(i)
      if (!i) { setStatus('Waiting for phone…'); setTimeout(() => location.reload(), 3000); return }
      try { await fetchCsrf(); setPaired(true); setSettings(await fetchSettings()) }
      catch { setPaired(false); setStatus('Pairing required') }
    })
  }, [])

  useEffect(() => { if (paired) refresh() }, [paired, query, importantOnly, view])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === '/' && document.activeElement !== searchRef.current) {
        e.preventDefault(); searchRef.current?.focus(); return
      }
      if (e.key === 'Escape') { setSelected(null); return }
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'v') {
        navigator.clipboard?.readText().then((t) => {
          if (t && /^https?:\/\//.test(t.trim())) addLink(t.trim()).then(refresh)
        })
      }
      if ((e.key === 'j' || e.key === 'k') && !selected) {
        const i = selected ? bookmarks.indexOf(selected) : -1
        const next = e.key === 'j' ? Math.min(bookmarks.length - 1, i + 1) : Math.max(0, i - 1)
        setSelected(bookmarks[next] ?? null)
      }
      if (e.key === 'Enter' && !selected && bookmarks[0]) setSelected(bookmarks[0])
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [bookmarks, selected, query])

  const onDrop = (e: DragEvent) => {
    e.preventDefault()
    const url = e.dataTransfer?.getData('text/uri-list') || e.dataTransfer?.getData('text/plain') || ''
    if (/^https?:\/\//.test(url.trim())) addLink(url.trim()).then(refresh)
  }

  if (!paired) return <PairScreen info={info} onPaired={async (pin) => {
    const ok = await pair(pin)
    if (ok) { await fetchCsrf(); setPaired(true); setSettings(await fetchSettings()) }
    return ok
  }} />

  return (
    <div class={`app-shell effects-${effects.toLowerCase()}`}
      onDragOver={(e) => e.preventDefault()} onDrop={onDrop as any}>
      <Toolbar
        name={APP_NAME} query={query} onQuery={setQuery} searchRef={searchRef}
        importantOnly={importantOnly} onImportant={() => setImportantOnly(!importantOnly)}
        view={view} onView={setView} effects={effects} onEffects={setEffects}
        status={status} onAdd={(url) => addLink(url).then(refresh)}
        onLogout={() => logout().then(() => { setPaired(false); location.reload() })}
      />
      {settings && <div class="ambient" data-preset={settings.backgroundType} data-theme={settings.themeMode} />}
      <Grid items={bookmarks} onSelect={setSelected} />
      {selected && <Details item={selected} onClose={() => setSelected(null)} onChanged={refresh} />}
    </div>
  )
}
