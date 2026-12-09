import type { Bookmark } from '../lib/api'
import { icon } from '../lib/icons'

interface Props {
  items: Bookmark[]
  grid: boolean
  onSelect: (b: Bookmark) => void
}

export function Grid({ items, grid, onSelect }: Props) {
  if (items.length === 0) {
    return <p class="empty">No bookmarks found.</p>
  }
  return (
    <main class={grid ? 'masonry' : 'rows'}>
      {items.map((b) => {
        const hasImage = b.imageWidth > 0 && b.imageHeight > 0
        const title = b.title || b.url
        return (
          <article
            class={grid ? 'tile' : 'row'}
            key={b.id}
            onClick={() => onSelect(b)}
            tabIndex={0}
            onKeyDown={(e) => { if ((e as KeyboardEvent).key === 'Enter') onSelect(b) }}
            aria-label={title}
            title={title}
          >
            {hasImage
              ? <img src={`/images/${b.id}`} alt="" loading="lazy" width={b.imageWidth} height={b.imageHeight} />
              : <div class="tile-fallback">{title.slice(0, 1).toUpperCase()}</div>}
            {b.important && <span class="tile-star" dangerouslySetInnerHTML={{ __html: icon('star', 14) }} />}
          </article>
        )
      })}
    </main>
  )
}
