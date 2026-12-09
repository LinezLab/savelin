import { useState } from 'preact/hooks'
import type { Bookmark } from '../lib/api'
import { icon } from '../lib/icons'

export type SortKey = 'newest' | 'oldest' | 'title'

interface Props {
  items: Bookmark[]
  view: 'library' | 'trash'
  grid: boolean
  sort: SortKey
  query: string
  importantOnly: boolean
  status: string
  onQuery: (v: string) => void
  onView: (v: 'library' | 'trash') => void
  onGrid: (grid: boolean) => void
  onSort: (s: SortKey) => void
  onImportant: () => void
  onAdd: (url: string, isPrivate: boolean) => void
  onLogout: () => void
  searchRef: any
}

export function Toolbar(p: Props) {
  const [adding, setAdding] = useState(false)
  const [newUrl, setNewUrl] = useState('')

  const save = (isPrivate: boolean) => {
    const url = newUrl.trim()
    if (!/^https?:\/\//.test(url)) return
    p.onAdd(url, isPrivate)
    setNewUrl('')
    setAdding(false)
  }

  return (
    <header class="topbar">
      <div class="topbar-row">
        <a class="brand" href="/" aria-label="Sonil home">Sonil</a>
        <label class="search-field">
          <span class="search-icon" dangerouslySetInnerHTML={{ __html: icon('search', 16) }} />
          <input
            ref={p.searchRef}
            placeholder="Search links, titles, tags"
            value={p.query}
            onInput={(e) => p.onQuery((e.target as HTMLInputElement).value)}
            aria-label="Search bookmarks"
          />
        </label>
        <button class="icon-btn" onClick={() => setAdding(!adding)} aria-label="Add link" aria-expanded={adding}
          dangerouslySetInnerHTML={{ __html: icon('library', 18) }} />
        <button class="text-btn" onClick={p.onLogout}>Exit</button>
      </div>

      {adding && (
        <form class="add-row" onSubmit={(e) => { e.preventDefault(); save(false) }}>
          <input
            class="add-input"
            placeholder="Paste a link…"
            value={newUrl}
            onInput={(e) => setNewUrl((e.target as HTMLInputElement).value)}
            aria-label="New link URL"
            autofocus
          />
          <button class="btn" type="submit">Save</button>
          <button class="btn" type="button" onClick={() => save(true)}>Save to vault</button>
          <button class="icon-btn ghost" type="button" aria-label="Cancel" onClick={() => setAdding(false)}
            dangerouslySetInnerHTML={{ __html: icon('x', 16) }} />
        </form>
      )}

      <nav class="topbar-nav" aria-label="Library views">
        <button class={p.view === 'library' ? 'nav-link active' : 'nav-link'} onClick={() => p.onView('library')}>Library</button>
        <button class={p.view === 'trash' ? 'nav-link active' : 'nav-link'} onClick={() => p.onView('trash')}>Trash</button>
        <button class={p.importantOnly ? 'nav-link active' : 'nav-link'} onClick={p.onImportant}>Important</button>
        <span class="nav-spacer" />
        <button class={p.grid ? 'nav-link icon active' : 'nav-link icon'} onClick={() => p.onGrid(true)} aria-label="Grid view"
          dangerouslySetInnerHTML={{ __html: icon('grid', 16) }} />
        <button class={!p.grid ? 'nav-link icon active' : 'nav-link icon'} onClick={() => p.onGrid(false)} aria-label="List view"
          dangerouslySetInnerHTML={{ __html: icon('list', 16) }} />
        <label class="sort">
          <span class="sort-icon" dangerouslySetInnerHTML={{ __html: icon('filter', 15) }} />
          <select value={p.sort} onChange={(e) => p.onSort((e.target as HTMLSelectElement).value as SortKey)} aria-label="Sort bookmarks">
            <option value="newest">Newest</option>
            <option value="oldest">Oldest</option>
            <option value="title">A–Z</option>
          </select>
        </label>
        <span class="status">{p.status}</span>
      </nav>
    </header>
  )
}
