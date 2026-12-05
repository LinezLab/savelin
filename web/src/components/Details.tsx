import type { Bookmark } from '../lib/api'

interface Props { item: Bookmark; onClose: () => void; onChanged: () => void }

export function Details({ item, onClose }: Props) {
  return (
    <div class="overlay" onClick={onClose}>
      <section class="details glass" onClick={(e) => e.stopPropagation()} role="dialog" aria-label="Bookmark details">
        <button class="chip close" onClick={onClose} aria-label="Close details">✕</button>
        {item.imageWidth > 0 && <img class="hero" src={`/images/${item.id}`} alt="" width={item.imageWidth} height={item.imageHeight} />}
        <h1>{item.displayTitle || item.title || item.url}</h1>
        {(item.siteName || item.platform) && <p class="source">{item.siteName || item.platform}{item.author ? ` · ${item.author}` : ''}</p>}
        <div class="stats">
          {item.postedAt && <span>{item.postedAt}</span>}
          {item.likesText && <span>♥ {item.likesText}</span>}
          {item.commentsText && <span>💬 {item.commentsText}</span>}
        </div>
        {item.description && <p class="description">{item.description}</p>}
        {item.caption && <p class="caption">{item.caption}</p>}
        {item.notes && <p class="notes">{item.notes}</p>}
        <div class="chips">{item.tags.map((t) => <span class="chip" key={t}>#{t}</span>)}</div>
        <div class="actions">
          <button class="chip" onClick={() => navigator.clipboard?.writeText(item.url)}>Copy link</button>
          <a class="chip" href={item.url} target="_blank" rel="noopener noreferrer">Open</a>
        </div>
      </section>
    </div>
  )
}
