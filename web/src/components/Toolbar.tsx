import { useRef } from 'preact/hooks'

interface Props {
  name: string
  query: string
  onQuery: (v: string) => void
  searchRef: any
  importantOnly: boolean
  onImportant: () => void
  view: 'library' | 'trash'
  onView: (v: 'library' | 'trash') => void
  effects: 'FULL' | 'LIGHT' | 'OFF'
  onEffects: (v: 'FULL' | 'LIGHT' | 'OFF') => void
  status: string
  onAdd: (url: string) => void
  onLogout: () => void
}

export function Toolbar(p: Props) {
  const input = useRef<HTMLInputElement>(null)
  return (
    <header class="glass toolbar">
      <h1>{p.name}</h1>
      <input
        ref={p.searchRef}
        class="search"
        placeholder="Search links, titles, tags…"
        value={p.query}
        onInput={(e) => p.onQuery((e.target as HTMLInputElement).value)}
        aria-label="Search bookmarks"
      />
      <button class={p.importantOnly ? 'chip selected' : 'chip'} onClick={p.onImportant} aria-label="Important only">Important</button>
      <button class={p.view === 'library' ? 'chip selected' : 'chip'} onClick={() => p.onView('library')}>Library</button>
      <button class={p.view === 'trash' ? 'chip selected' : 'chip'} onClick={() => p.onView('trash')}>Trash</button>
      <button class="chip" onClick={() => p.onEffects(p.effects === 'FULL' ? 'LIGHT' : p.effects === 'LIGHT' ? 'OFF' : 'FULL')} aria-label="Effects level">FX: {p.effects}</button>
      <button class="chip" onClick={() => { const u = prompt('Add a link'); if (u && /^https?:\/\//.test(u)) p.onAdd(u) }} aria-label="Add link">Add</button>
      <span class="status">{p.status}</span>
      <button class="chip" onClick={p.onLogout} aria-label="Sign out">Exit</button>
    </header>
  )
}
