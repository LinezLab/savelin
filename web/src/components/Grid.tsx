import { useLayoutEffect, useRef } from 'preact/hooks'
import type { Bookmark } from '../lib/api'
import { icon } from '../lib/icons'

interface Props {
  items: Bookmark[]
  grid: boolean
  onSelect: (b: Bookmark) => void
}

export function Grid({ items, grid, onSelect }: Props) {
  const trackRef = useRef<HTMLDivElement>(null)

  // Desktop masonry: tile images keep their natural height, and each following tile fills the
  // shortest column. Placement still walks the bookmark list in order instead of pouring it down
  // one column first, so the reading order matches the phone app.
  useLayoutEffect(() => {
    if (!grid) return
    const track = trackRef.current
    if (!track) return

    let frame = 0
    const layout = () => {
      frame = 0
      const width = track.clientWidth
      if (width <= 0) return
      const gap = 10
      const narrow = window.matchMedia('(max-width: 640px)').matches
      const columns = narrow ? 2 : Math.max(1, Math.floor((width + gap) / (180 + gap)))
      const tileWidth = (width - gap * (columns - 1)) / columns
      const heights = Array.from({ length: columns }, () => 0)
      const tiles = Array.from(track.querySelectorAll<HTMLElement>('.tile'))
      tiles.forEach((tile) => {
        tile.style.width = `${tileWidth}px`
        let column = 0
        for (let i = 1; i < columns; i++) {
          if (heights[i] < heights[column]) column = i
        }
        tile.style.transform = `translate3d(${column * (tileWidth + gap)}px, ${heights[column]}px, 0)`
        heights[column] += tile.offsetHeight + gap
      })
      const used = heights.filter((height) => height > 0)
      track.style.height = `${Math.max(0, ...used.map((height) => height - gap))}px`
    }
    const schedule = () => {
      if (frame === 0) frame = requestAnimationFrame(layout)
    }

    layout()
    window.addEventListener('resize', schedule)
    window.addEventListener('load', schedule)
    const images = Array.from(track.querySelectorAll<HTMLImageElement>('img'))
    images.forEach((img) => img.addEventListener('load', schedule))

    return () => {
      window.removeEventListener('resize', schedule)
      window.removeEventListener('load', schedule)
      images.forEach((img) => img.removeEventListener('load', schedule))
      if (frame !== 0) cancelAnimationFrame(frame)
    }
  }, [grid, items])

  if (items.length === 0) {
    return <p class="empty">No bookmarks found.</p>
  }

  const tiles = items.map((b) => {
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
  })

  return (
    <main class={grid ? 'masonry' : 'rows'}>
      {grid ? <div class="masonry-track" ref={trackRef}>{tiles}</div> : tiles}
    </main>
  )
}
