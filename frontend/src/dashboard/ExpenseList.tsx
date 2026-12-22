import { useEffect, useRef, useState } from 'react'
import CategoryIcon from '../components/CategoryIcon.tsx'
import { api, type Expense } from '../lib/api.ts'
import { capitalize, dayLabel, money, monthEnd, monthLabel } from '../lib/format.ts'
import { leanToPointer } from '../lib/motion.ts'
import { useSession } from '../lib/session.tsx'
import { useLoad } from '../lib/useLoad.ts'
import CategoryOptions from './CategoryOptions.tsx'
import EditDialog from './EditDialog.tsx'
import { PAYMENT_MODES } from './paymentModes.ts'

interface Props {
  month: string
  today: string
  category: string
  search: string
  onFilter: (changes: Record<string, string>) => void
  /** Goes up when something else (the chat) may have changed the expenses. */
  version: number
  /** Called after an edit or delete, so the totals can catch up. */
  onChanged: () => void
}

export default function ExpenseList({ month, today, category, search, onFilter, version, onChanged }: Props) {
  const { signedOut } = useSession()
  const filter = `${month}|${category}|${search}`
  const [paging, setPaging] = useState({ filter, page: 0 })
  const page = paging.filter === filter ? paging.page : 0 // a new filter starts at the first page
  const [editing, setEditing] = useState<Expense>()

  const categories = useLoad('categories', api.categories, signedOut)
  const { data, error, loading, reload } = useLoad(
    `${filter}|${page}|${version}`,
    (signal) =>
      api.expenses({ from: `${month}-01`, to: monthEnd(month), categoryId: category, q: search, page }, signal),
    signedOut,
  )

  function changed() {
    setEditing(undefined)
    // Deleting the last row of a later page would leave an empty page behind.
    if (data && data.items.length === 1 && page > 0) setPaging({ filter, page: page - 1 })
    reload()
    onChanged()
  }

  /** "Groceries" belongs to "Food", which is what the icons are for. */
  function topLevel(id: number | null): string | undefined {
    const category = categories.data?.find((c) => c.id === id)
    return category?.parentId ? topLevel(category.parentId) : category?.name
  }

  const pages = data ? Math.ceil(data.total / data.size) : 0
  return (
    <section className="card lit flat" aria-labelledby="expenses" {...leanToPointer}>
      <h2 id="expenses">Expenses</h2>
      <div className="filters">
        <SearchBox key={month} value={search} onChange={(q) => onFilter({ q })} />
        <select
          aria-label="Category"
          value={category}
          onChange={(e) => onFilter({ category: e.target.value })}
        >
          <option value="">All categories</option>
          <CategoryOptions categories={categories.data ?? []} />
        </select>
      </div>

      {error && (
        <p className="error" role="alert">
          {error}{' '}
          <button type="button" className="link-button" onClick={reload}>
            Try again
          </button>
        </p>
      )}
      {!data && loading && (
        <div role="status">
          <span className="visually-hidden">Loading expenses…</span>
          {Array.from({ length: 6 }, (_, i) => (
            <div key={i} className="skeleton row" />
          ))}
        </div>
      )}
      {data && data.total === 0 && (
        <p className="muted">
          {category || search
            ? 'No expenses match. '
            : `No expenses in ${monthLabel(month)}.`}
          {(category || search) && (
            <button type="button" className="link-button" onClick={() => onFilter({ q: '', category: '' })}>
              Clear filters
            </button>
          )}
        </p>
      )}
      {data && data.items.length > 0 && (
        <table className="expenses" aria-busy={loading}>
          <thead>
            <tr>
              <th scope="col">Date</th>
              <th scope="col">What</th>
              <th scope="col">Category</th>
              <th scope="col">Paid with</th>
              <th scope="col" className="number">
                Amount
              </th>
              <th scope="col">
                <span className="visually-hidden">Edit</span>
              </th>
            </tr>
          </thead>
          <tbody>
            {data.items.map((e, i) => {
              const name = capitalize(e.merchant ?? 'Expense')
              return (
                <tr key={e.id} style={{ animationDelay: `${Math.min(i, 12) * 40}ms` }}>
                  <td className="cell-date">{dayLabel(e.date)}</td>
                  <td className="cell-what">
                    <div className="what">
                      <span className="tile">
                        <CategoryIcon name={topLevel(e.categoryId)} />
                      </span>
                      <span>
                        {name}
                        {e.note && <span className="muted note">{e.note}</span>}
                      </span>
                    </div>
                  </td>
                  <td className="cell-category">{e.category ?? 'No category'}</td>
                  <td className="cell-mode">{e.paymentMode ? PAYMENT_MODES[e.paymentMode] : ''}</td>
                  <td className="cell-amount number">{money(e.amount, e.currency)}</td>
                  <td className="cell-edit">
                    <button
                      type="button"
                      className="link-button"
                      onClick={() => setEditing(e)}
                      disabled={!categories.data}
                      aria-label={`Edit ${name}, ${money(e.amount, e.currency)}`}
                    >
                      Edit
                    </button>
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      )}
      {data && pages > 1 && (
        <nav className="pager" aria-label="Pages">
          <button type="button" className="button quiet" disabled={page === 0} onClick={() => setPaging({ filter, page: page - 1 })}>
            Newer
          </button>
          <span>
            Page {page + 1} of {pages}
          </span>
          <button type="button" className="button quiet" disabled={page + 1 >= pages} onClick={() => setPaging({ filter, page: page + 1 })}>
            Older
          </button>
        </nav>
      )}
      {editing && categories.data && (
        <EditDialog
          expense={editing}
          categories={categories.data}
          today={today}
          onClose={() => setEditing(undefined)}
          onDone={changed}
        />
      )}
    </section>
  )
}

/** Waits for a pause in typing before searching. */
function SearchBox({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  const [text, setText] = useState(value)
  const sent = useRef(value)
  const latest = useRef(onChange)
  useEffect(() => {
    latest.current = onChange
  })

  useEffect(() => {
    // Changed from outside, for example by "Clear filters" or the Back button.
    if (value !== sent.current) {
      sent.current = value
      setText(value)
    }
  }, [value])

  useEffect(() => {
    const trimmed = text.trim()
    if (trimmed === sent.current) return
    const timer = setTimeout(() => {
      sent.current = trimmed
      latest.current(trimmed)
    }, 300)
    return () => clearTimeout(timer)
  }, [text])

  return (
    <input
      type="search"
      aria-label="Search expenses"
      placeholder="Search, e.g. swiggy"
      value={text}
      onChange={(e) => setText(e.target.value)}
    />
  )
}
