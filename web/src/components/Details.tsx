import { useState } from 'preact/hooks'
import type { Bookmark } from '../lib/api'
import { updateBookmark, archiveBookmark, restoreBookmark } from '../lib/api'

interface Props { item: Bookmark; onClose: () => void; onChanged: () => void }

export function Details({ item, onClose, onChanged }: Props) {
  const [title, setTitle] = useState(item.title)
  const [notes, setNotes] = useState(item.notes)
  const [tagText, setTagText] = useState(item.tags.join(', '))
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')

  const run = async (action: () => Promise<boolean>) => {
    if (busy) return
    setBusy(true)
    setError('')
    const ok = await action()
    setBusy(false)
    if (ok) onChanged()
    else setError('Change failed. Check the connection and try again.')
  }

  const save = () => run(() => updateBookmark(item.id, {
    title,
    notes,
    tags: tagText.split(',').map((t) => t.trim().replace(/^#/, '')).filter(Boolean),
  }))

  return (
    <div class="overlay" onClick={onClose}>
      <section class="details glass" onClick={(e) => e.stopPropagation()} role="dialog" aria-label="Bookmark details">
        <button class="chip close" onClick={onClose} aria-label="Close details">✕</button>
        {item.imageWidth > 0 && <img class="hero" src={`/images/${item.id}`} alt="" width={item.imageWidth} height={item.imageHeight} />}
        <h1>{item.title || item.url}</h1>
        {(item.siteName || item.platform) && <p class="source">{item.siteName || item.platform}{item.author ? ` · ${item.author}` : ''}</p>}
        <div class="stats">
          {item.postedAt && <span>{item.postedAt}</span>}
          {item.likesText && <span>♥ {item.likesText}</span>}
          {item.commentsText && <span>💬 {item.commentsText}</span>}
        </div>
        {item.description && <p class="description">{item.description}</p>}
        {item.caption && <p class="caption">{item.caption}</p>}

        <label class="field">
          <span>Title</span>
          <input value={title} onInput={(e) => setTitle((e.target as HTMLInputElement).value)} maxLength={500} />
        </label>
        <label class="field">
          <span>Tags (comma separated)</span>
          <input value={tagText} onInput={(e) => setTagText((e.target as HTMLInputElement).value)} />
        </label>
        <label class="field">
          <span>Notes</span>
          <textarea value={notes} onInput={(e) => setNotes((e.target as HTMLTextAreaElement).value)} rows={4} />
        </label>
        {error && <p class="error">{error}</p>}

        <div class="actions">
          <button class="chip primary" disabled={busy} onClick={save}>Save</button>
          <button class="chip" disabled={busy} onClick={() => run(() => updateBookmark(item.id, { important: !item.important }))}>
            {item.important ? 'Unstar' : 'Star'}
          </button>
          {item.archived
            ? <button class="chip" disabled={busy} onClick={() => run(() => restoreBookmark(item.id))}>Restore</button>
            : <button class="chip" disabled={busy} onClick={() => run(() => archiveBookmark(item.id))}>Move to Trash</button>}
          <button class="chip" onClick={() => navigator.clipboard?.writeText(item.url)}>Copy link</button>
          <a class="chip" href={item.url} target="_blank" rel="noopener noreferrer">Open</a>
        </div>
      </section>
    </div>
  )
}
