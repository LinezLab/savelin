import { useEffect, useMemo, useRef, useState } from 'preact/hooks'
import { createPortal } from 'preact/compat'
import { APP_NAME, fetchInfo, pairWithDevice, restoreSession, fetchBookmarks, fetchSettings, addLink, logout } from './lib/api'
import type { Bookmark, ServerInfo } from './lib/api'
import { Grid } from './components/Grid'
import { Details } from './components/Details'
import { PairScreen } from './components/PairScreen'
import { Toolbar } from './components/Toolbar'
import type { SortKey } from './components/Toolbar'

type View = 'library' | 'trash'

export function App() {
  const [info, setInfo] = useState<ServerInfo | null>(null)
  const [paired, setPaired] = useState(false)
  const [bookmarks, setBookmarks] = useState<Bookmark[]>([])
  const [query, setQuery] = useState('')
  const [importantOnly, setImportantOnly] = useState(false)
  const [view, setView] = useState<View>('library')
  const [grid, setGrid] = useState(true)
  const [sort, setSort] = useState<SortKey>('newest')
  const [selected, setSelected] = useState<Bookmark | null>(null)
  const [status, setStatus] = useState('Connecting…')
  const searchRef = useRef<HTMLInputElement>(null)

  const refresh = async () => {
    try {
      const params: Record<string, string> = { q: query, limit: '200' }
      if (importantOnly) params.important = 'true'
      if (view === 'trash') params.archived = 'true'
      // Follow the cursor so every bookmark is shown, not just the first page.
      const all: Bookmark[] = []
      let cursor = '0'
      for (let page = 0; page < 50; page++) {
        const batch = await fetchBookmarks({ ...params, cursor })
        all.push(...batch)
        if (batch.length < 200) break
        cursor = String(batch[batch.length - 1].id)
      }
      setBookmarks(all)
      setStatus(`${all.length} items`)
    } catch {
      setStatus('Connection lost')
    }
  }

  useEffect(() => {
    fetchInfo().then(async (i) => {
      setInfo(i)
      if (!i) { setStatus('Waiting for phone…'); return }
      const restored = await restoreSession()
      setPaired(restored)
      if (restored) { await fetchSettings(); refresh() } else setStatus('Pairing required')
    })
  }, [])

  useEffect(() => { if (paired) refresh() }, [paired, query, importantOnly, view])

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const typing = ['INPUT', 'TEXTAREA', 'SELECT'].includes((e.target as HTMLElement)?.tagName)
      if (e.key === '/' && !typing) { e.preventDefault(); searchRef.current?.focus(); return }
      if (e.key === 'Escape') { setSelected(null); return }
      if (typing) return
      if ((e.key === 'j' || e.key === 'k') && !selected) {
        const i = selected ? bookmarks.indexOf(selected) : -1
        const next = e.key === 'j' ? Math.min(bookmarks.length - 1, i + 1) : Math.max(0, i - 1)
        setSelected(bookmarks[next] ?? null)
      }
      if (e.key === 'Enter' && !selected && bookmarks[0]) setSelected(bookmarks[0])
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [bookmarks, selected])

  const sorted = useMemo(() => {
    const copy = [...bookmarks]
    if (sort === 'title') copy.sort((a, b) => (a.title || a.url).localeCompare(b.title || b.url))
    else copy.sort((a, b) => sort === 'newest' ? b.createdAt - a.createdAt : a.createdAt - b.createdAt)
    return copy
  }, [bookmarks, sort])

  const onDrop = (e: DragEvent) => {
    e.preventDefault()
    const url = e.dataTransfer?.getData('text/uri-list') || e.dataTransfer?.getData('text/plain') || ''
    if (/^https?:\/\//.test(url.trim())) addLink(url.trim()).then(refresh)
  }

  if (!paired) {
    return <PairScreen info={info} onApprove={async () => {
      const ok = await pairWithDevice()
      if (ok) { setPaired(true); refresh() }
      return ok
    }} />
  }

  const overlayRoot = document.getElementById('overlay-root')

  return (
    <>
      <div class={selected ? 'app-shell is-blurred' : 'app-shell'}
        onDragOver={(e) => e.preventDefault()} onDrop={onDrop as any}>
        <Toolbar
          items={bookmarks} view={view} grid={grid} sort={sort} query={query}
          importantOnly={importantOnly} status={status} searchRef={searchRef}
          onQuery={setQuery} onView={setView} onGrid={setGrid} onSort={setSort}
          onImportant={() => setImportantOnly(!importantOnly)}
          onAdd={(url, isPrivate) => addLink(url, isPrivate).then(refresh)}
          onLogout={() => logout().then(() => { setPaired(false); location.reload() })}
        />
        <Grid items={sorted} grid={grid} onSelect={setSelected} />
      </div>
      {selected && overlayRoot && createPortal(
        <Details item={selected} onClose={() => setSelected(null)} onChanged={() => {
          setSelected(null)
          refresh()
        }} />,
        overlayRoot,
      )}
    </>
  )
}
