import type { Bookmark } from '../lib/api'
import { archiveBookmark, restoreBookmark, updateBookmark } from '../lib/api'

interface Props { item: Bookmark; onClose: () => void; onChanged: () => void }

export function Details({ item, onClose, onChanged }: Props) {
  const edit = async () => {
    const title = window.prompt('Title', item.title)
    if (title === null) return
    const notes = window.prompt('Notes', item.notes)
    if (notes === null) return
    const tags = window.prompt('Tags (comma-separated)', item.tags.join(', '))
    if (tags === null) return
    if (await updateBookmark(item.id, { title, notes, tags: tags.split(',').map((tag) => tag.trim()).filter(Boolean) })) onChanged()
  }
  const toggleImportant = async () => { if (await updateBookmark(item.id, { important: !item.important })) onChanged() }
  const moveToTrash = async () => { if (await archiveBookmark(item.id)) { onChanged(); onClose() } }
  const restore = async () => { if (await restoreBookmark(item.id)) { onChanged(); onClose() } }

  return (
    <div class="overlay" onClick={onClose}>
      <section class="details glass" onClick={(event) => event.stopPropagation()} role="dialog" aria-label="Bookmark details">
        <button class="chip close" onClick={onClose} aria-label="Close details">✕</button>
        {item.imageWidth > 0 && <img class="hero" src={`/images/${item.id}`} alt="" width={item.imageWidth} height={item.imageHeight} />}
        <h1>{item.title || item.url}</h1>
        {(item.siteName || item.platform) && <p class="source">{item.siteName || item.platform}{item.author ? ` · ${item.author}` : ''}</p>}
        <div class="stats">
          {item.postedAt && <span>{item.postedAt}</span>}{item.likesText && <span>♥ {item.likesText}</span>}{item.commentsText && <span>💬 {item.commentsText}</span>}
        </div>
        {item.description && <p class="description">{item.description}</p>}
        {item.caption && <p class="caption">{item.caption}</p>}
        {item.notes && <p class="notes">{item.notes}</p>}
        <div class="chips">{item.tags.map((tag) => <span class="chip" key={tag}>#{tag}</span>)}</div>
        <div class="actions">
          <button class="chip" onClick={() => navigator.clipboard?.writeText(item.url)}>Copy link</button>
          <a class="chip" href={item.url} target="_blank" rel="noopener noreferrer">Open</a>
          <button class="chip" onClick={edit}>Edit</button>
          {!item.archived && <button class="chip" onClick={toggleImportant}>{item.important ? 'Unmark important' : 'Mark important'}</button>}
          {item.archived
            ? <button class="chip" onClick={restore}>Restore</button>
            : <button class="chip" onClick={moveToTrash}>Move to Trash</button>}
        </div>
      </section>
    </div>
  )
}
