import type { Bookmark } from '../lib/api'

interface Props { items: Bookmark[]; onSelect: (b: Bookmark) => void }

export function Grid({ items, onSelect }: Props) {
  return (
    <main class="grid">
      {items.map((b) => {
        const hasImage = b.imageWidth > 0 && b.imageHeight > 0
        return (
          <article class="card glass" key={b.id} onClick={() => onSelect(b)} tabindex="0"
            onKeyDown={(e) => { if ((e as KeyboardEvent).key === 'Enter') onSelect(b) }}>
            {hasImage && <img src={`/images/${b.id}`} alt="" loading="lazy" width={b.imageWidth} height={b.imageHeight} />}
            <div class="card-body">
              <h2>{b.title || b.url}</h2>
              {(b.siteName || b.platform) && <p class="source">{b.siteName || b.platform}</p>}
              <p class="caption">{b.description || b.caption}</p>
              <div class="chips">
                {b.tags.slice(0, 6).map((t) => <span class="chip" key={t}>#{t}</span>)}
              </div>
              <div class="stats">
                {b.postedAt && <span>{b.postedAt}</span>}
                {b.likesText && <span>♥ {b.likesText}</span>}
                {b.commentsText && <span>💬 {b.commentsText}</span>}
              </div>
            </div>
          </article>
        )
      })}
      {items.length === 0 && <p class="empty">No bookmarks found.</p>}
    </main>
  )
}
