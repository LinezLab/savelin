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
  onAdd: (url: string) => void
  onLogout: () => void
  searchRef: any
}

export function Toolbar(p: Props) {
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
        <button class="icon-btn" onClick={() => { const u = prompt('Add a link'); if (u && /^https?:\/\//.test(u)) p.onAdd(u) }}
          aria-label="Add link" dangerouslySetInnerHTML={{ __html: icon('library', 18) }} />
        <button class="text-btn" onClick={p.onLogout}>Exit</button>
      </div>
      <nav class="topbar-nav" aria-label="Library views">
        <button class={p.view === 'library' ? 'nav-link active' : 'nav-link'} onClick={() => p.onView('library')}>Library</button>
        <button class={p.view === 'trash' ? 'nav-link active' : 'nav-link'} onClick={() => p.onView('trash')}>Trash</button>
        <button class={p.importantOnly ? 'nav-link active' : 'nav-link'} onClick={p.onImportant}>Important</button>
        <span class="nav-spacer" />
        <button class={p.grid ? 'nav-link icon' : 'nav-link'} onClick={() => p.onGrid(true)} aria-label="Grid view"
          dangerouslySetInnerHTML={{ __html: icon('grid', 16) }} />
        <button class={!p.grid ? 'nav-link icon' : 'nav-link'} onClick={() => p.onGrid(false)} aria-label="List view"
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
