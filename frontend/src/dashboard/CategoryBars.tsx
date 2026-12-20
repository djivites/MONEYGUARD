import CategoryIcon from '../components/CategoryIcon.tsx'
import type { Summary } from '../lib/api.ts'
import { money } from '../lib/format.ts'

interface Props {
  categories: Summary['categories']
  total: number
  selected: string
  onSelect: (id: string) => void
}

/** One bar per top-level category, longest first. Choosing one filters the list beside it. */
export default function CategoryBars({ categories, total, selected, onSelect }: Props) {
  const largest = Math.max(...categories.map((c) => c.total))
  return (
    <ul className="bars">
      {categories.map((c) => {
        const id = c.id === null ? '' : String(c.id)
        const row = (
          <>
            <span className="tile">
              <CategoryIcon name={c.name} />
            </span>
            <span className="bar-name">{c.name ?? 'No category'}</span>
            <span className="bar-value">
              {money(c.total)} <span className="muted">{share(c.total, total)}</span>
            </span>
            <span className="bar-track">
              <span style={{ width: `${(c.total / largest) * 100}%` }} />
            </span>
          </>
        )
        return (
          <li key={id || 'none'}>
            {id ? (
              <button type="button" aria-pressed={id === selected} onClick={() => onSelect(id)}>
                {row}
              </button>
            ) : (
              <div>{row}</div>
            )}
          </li>
        )
      })}
    </ul>
  )
}

function share(part: number, total: number): string {
  const percent = (part / total) * 100
  return percent < 1 ? '<1%' : `${Math.round(percent)}%`
}
