import { useEffect, useRef, useState, type FormEvent } from 'react'
import { api, type Category, type Expense, type PaymentMode } from '../lib/api.ts'
import { capitalize } from '../lib/format.ts'
import CategoryOptions from './CategoryOptions.tsx'
import { PAYMENT_MODES } from './paymentModes.ts'

interface Props {
  expense: Expense
  categories: Category[]
  today: string
  onClose: () => void
  onDone: () => void
}

export default function EditDialog({ expense, categories, today, onClose, onDone }: Props) {
  const dialog = useRef<HTMLDialogElement>(null)
  const [busy, setBusy] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const [error, setError] = useState<string>()

  useEffect(() => {
    const element = dialog.current
    element?.showModal()
    return () => element?.close()
  }, [])

  async function run(action: () => Promise<unknown>) {
    setBusy(true)
    setError(undefined)
    try {
      await action()
      onDone()
    } catch (err) {
      setError((err as Error).message)
      setBusy(false)
    }
  }

  function save(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const form = new FormData(event.currentTarget)
    const text = (name: string) => String(form.get(name) ?? '').trim()
    void run(() =>
      api.saveExpense(expense.id, {
        amount: Number(text('amount')),
        merchant: text('merchant') || null,
        categoryId: Number(text('categoryId')),
        date: text('date'),
        paymentMode: (text('paymentMode') || null) as PaymentMode | null,
        note: text('note'),
      }),
    )
  }

  return (
    <dialog
      ref={dialog}
      aria-labelledby="edit-title"
      onCancel={(e) => {
        e.preventDefault()
        if (!busy) onClose()
      }}
    >
      <h2 id="edit-title">Edit expense</h2>
      <form onSubmit={save}>
        <label>
          Amount {expense.currency === 'INR' ? '(₹)' : `(${expense.currency})`}
          <input
            name="amount"
            type="number"
            inputMode="decimal"
            min="0.01"
            max="9999999999.99"
            step="0.01"
            required
            defaultValue={expense.amount}
          />
        </label>
        <label>
          What
          <input name="merchant" maxLength={200} defaultValue={expense.merchant ? capitalize(expense.merchant) : ''} />
        </label>
        <label>
          Category
          <select name="categoryId" required defaultValue={expense.categoryId ?? ''}>
            <option value="" disabled>
              Choose one
            </option>
            <CategoryOptions categories={categories} />
          </select>
        </label>
        <label>
          Date
          <input name="date" type="date" min="2000-01-01" max={today} required defaultValue={expense.date} />
        </label>
        <label>
          Paid with
          <select name="paymentMode" defaultValue={expense.paymentMode ?? ''}>
            <option value="">Not set</option>
            {Object.entries(PAYMENT_MODES).map(([value, label]) => (
              <option key={value} value={value}>
                {label}
              </option>
            ))}
          </select>
        </label>
        <label>
          Note
          <input name="note" maxLength={500} defaultValue={expense.note} />
        </label>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        {confirming ? (
          <div className="dialog-actions">
            <p>Delete this expense? You can't undo this.</p>
            <button
              type="button"
              className="button danger"
              disabled={busy}
              onClick={() => void run(() => api.deleteExpense(expense.id))}
            >
              Yes, delete
            </button>
            <button type="button" className="button quiet" disabled={busy} onClick={() => setConfirming(false)}>
              Keep it
            </button>
          </div>
        ) : (
          <div className="dialog-actions">
            <button className="button" disabled={busy}>
              {busy ? 'Saving…' : 'Save'}
            </button>
            <button type="button" className="button quiet" disabled={busy} onClick={onClose}>
              Cancel
            </button>
            <button type="button" className="link-button delete" disabled={busy} onClick={() => setConfirming(true)}>
              Delete
            </button>
          </div>
        )}
      </form>
    </dialog>
  )
}
