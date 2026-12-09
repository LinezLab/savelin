// Lucide outline icons (the same set the Android app ships), copied from app/src/main/res/drawable.
// Each value is the inner markup of a 24x24 viewBox vector.

export interface IconDef {
  paths: string[]
  fillRules?: (string | null)[]
}

const s = (d: string, extra?: string) => (extra ? `<path d="${d}" ${extra}/>` : `<path d="${d}"/>`)

export const ICONS: Record<string, IconDef> = {
  search: {
    paths: [
      s('m21 21-4.34-4.34'),
      s('M19 11A8 8 0 1 1 3 11a8 8 0 0 1 16 0Z'),
    ],
  },
  star: {
    paths: [
      s('M11.525 2.295a.53.53 0 0 1 .95 0l2.31 4.679a2.123 2.123 0 0 0 1.595 1.16l5.166.756a.53.53 0 0 1 .294.904l-3.736 3.638a2.123 2.123 0 0 0-.611 1.878l.882 5.14a.53.53 0 0 1-.771.56l-4.618-2.428a2.122 2.122 0 0 0-1.973 0L6.396 21.01a.53.53 0 0 1-.77-.56l.881-5.139a2.122 2.122 0 0 0-.611-1.879L2.16 9.795a.53.53 0 0 1 .294-.906l5.165-.755a2.122 2.122 0 0 0 1.597-1.16z'),
    ],
  },
  filter: {
    paths: [
      s('M3 6h18'),
      s('M7 12h10'),
      s('M10 18h4'),
    ],
  },
  grid: {
    paths: [
      s('M3 3h7v7H3z'),
      s('M14 3h7v7h-7z'),
      s('M14 14h7v7h-7z'),
      s('M3 14h7v7H3z'),
    ],
  },
  list: {
    paths: [
      s('M8 6h13'),
      s('M8 12h13'),
      s('M8 18h13'),
      s('M3 6h.01'),
      s('M3 12h.01'),
      s('M3 18h.01'),
    ],
  },
  trash: {
    paths: [
      s('M3 6h18'),
      s('M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6'),
      s('M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2'),
      s('M10 11v6'),
      s('M14 11v6'),
    ],
  },
  archive: {
    paths: [
      s('M3 3h18v5H3z'),
      s('M5 8v11a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8'),
      s('M10 12h4'),
    ],
  },
  more: {
    paths: [s('M5 12h.01'), s('M12 12h.01'), s('M19 12h.01')],
    fillRules: [null, null, null],
  },
  open: {
    paths: [
      s('M15 3h6v6'),
      s('M10 14 21 3'),
      s('M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6'),
    ],
  },
  refresh: {
    paths: [
      s('M21 12a9 9 0 1 1-3-6.7'),
      s('M21 3v6h-6'),
    ],
  },
  x: {
    paths: [s('M18 6 6 18'), s('m6 6 12 12')],
  },
  library: {
    paths: [
      s('m16 6 4 14'),
      s('M12 6v14'),
      s('M8 8v12'),
      s('M4 4v16'),
    ],
  },
}

/** Renders an inline SVG for a Lucide icon. */
export function icon(name: string, size = 18): string {
  const def = ICONS[name]
  if (!def) return ''
  const paths = def.paths.map((p, i) => {
    const rule = def.fillRules?.[i]
    return rule === 'evenodd'
      ? p.replace('<path ', '<path fill-rule="evenodd" ')
      : p
  }).join('')
  return `<svg viewBox="0 0 24 24" width="${size}" height="${size}" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">${paths}</svg>`
}
