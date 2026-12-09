import { useState } from 'preact/hooks'
import type { Bookmark } from '../lib/api'
import { archiveBookmark, restoreBookmark, updateBookmark } from '../lib/api'
import { icon } from '../lib/icons'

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
    <div class="detail-overlay" onClick={onClose} role="presentation">
      <section class="detail-panel" onClick={(e) => e.stopPropagation()} role="dialog" aria-label="Bookmark details">
        <div class="detail-head">
          <span class="detail-source">{item.siteName || item.platform || 'Link'}</span>
          <button class="icon-btn ghost" onClick={onClose} aria-label="Close details"
            dangerouslySetInnerHTML={{ __html: icon('x', 18) }} />
        </div>
        <div class="detail-hero-box">
          {item.imageWidth > 0
            ? <img class="detail-hero" src={`/images/${item.id}`} alt="" width={item.imageWidth} height={item.imageHeight} />
            : <div class="detail-hero-fallback">{(item.title || item.url).slice(0, 1).toUpperCase()}</div>}
        </div>
        {item.description && <p class="detail-description">{item.description}</p>}
        {item.caption && <p class="detail-caption">{item.caption}</p>}
        <div class="detail-stats">
          {item.postedAt && <span>{item.postedAt}</span>}
          {item.likesText && <span>♥ {item.likesText}</span>}
          {item.commentsText && <span>💬 {item.commentsText}</span>}
        </div>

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

        <div class="detail-actions">
          <button class="btn primary" disabled={busy} onClick={save}>Save</button>
          <button class="btn icon" disabled={busy} aria-label={item.important ? 'Unstar' : 'Star'}
            dangerouslySetInnerHTML={{ __html: icon('star', 16) }}
            onClick={() => run(() => updateBookmark(item.id, { important: !item.important }))} />
          {item.archived
            ? <button class="btn icon" disabled={busy} aria-label="Restore"
                dangerouslySetInnerHTML={{ __html: icon('archive', 16) }}
                onClick={() => run(() => restoreBookmark(item.id))} />
            : <button class="btn icon" disabled={busy} aria-label="Move to Trash"
                dangerouslySetInnerHTML={{ __html: icon('trash', 16) }}
                onClick={() => run(() => archiveBookmark(item.id))} />}
          <a class="btn icon" href={item.url} target="_blank" rel="noopener noreferrer" aria-label="Open link"
            dangerouslySetInnerHTML={{ __html: icon('open', 16) }} />
        </div>
      </section>
    </div>
  )
}
