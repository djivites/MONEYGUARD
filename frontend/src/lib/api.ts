const API_BASE = import.meta.env.VITE_API_BASE_URL ?? ''

export type HealthStatus = 'UP' | 'DOWN' | 'UNKNOWN'

export async function fetchHealth(signal?: AbortSignal): Promise<HealthStatus> {
  try {
    const res = await fetch(`${API_BASE}/actuator/health`, { signal })
    if (!res.ok) return 'DOWN'
    const body = (await res.json()) as { status?: string }
    return body.status === 'UP' ? 'UP' : 'DOWN'
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') throw err
    return 'DOWN'
  }
}

export type PaymentMode = 'UPI' | 'CASH' | 'CARD' | 'NETBANKING' | 'WALLET' | 'OTHER'

export interface Me {
  name: string | null
  /** The date in the user's own time zone, yyyy-MM-dd. */
  today: string
}

export interface Expense {
  id: string
  amount: number
  currency: string
  merchant: string | null
  categoryId: number | null
  category: string | null
  date: string
  paymentMode: PaymentMode | null
  note: string
}

export type ExpenseEdit = Pick<Expense, 'amount' | 'merchant' | 'date' | 'paymentMode' | 'note'> & {
  categoryId: number
}

export interface ExpensePage {
  items: Expense[]
  page: number
  size: number
  total: number
}

export interface Category {
  id: number
  name: string
  parentId: number | null
}

export interface Budget {
  /** The category, or "Total" for the budget over everything. */
  name: string
  limit: number
  /** This month so far. */
  spent: number
}

export interface Summary {
  month: string
  total: number
  count: number
  previousTotal: number
  previousThrough: string
  categories: { id: number | null; name: string | null; total: number; count: number }[]
  trend: { month: string; total: number }[]
  otherCurrencies: { currency: string; total: number; count: number }[]
}

export interface ExpenseQuery {
  from: string
  to: string
  categoryId?: string
  q?: string
  page: number
}

/** A failed request. Status 0 means the server could not be reached. */
export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.status = status
  }
}

async function request<T>(method: string, path: string, body?: unknown, signal?: AbortSignal): Promise<T> {
  let res: Response
  try {
    res = await fetch(`${API_BASE}${path}`, {
      method,
      signal,
      headers: body === undefined ? undefined : { 'Content-Type': 'application/json' },
      body: body === undefined ? undefined : JSON.stringify(body),
    })
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') throw err
    throw new ApiError(0, "Can't reach MoneyGuard. Check that you're online and try again.")
  }
  if (!res.ok) {
    const problem = (await res.json().catch(() => null)) as { detail?: string } | null
    const fallback = res.status >= 500 ? 'MoneyGuard had a problem. Try again in a moment.' : 'That did not work.'
    throw new ApiError(res.status, (res.status < 500 && problem?.detail) || fallback)
  }
  return (res.status === 204 ? undefined : await res.json()) as T
}

export const api = {
  login: (code: string) => request<void>('POST', '/api/auth/login', { code }),
  logout: () => request<void>('POST', '/api/auth/logout'),
  me: () => request<Me>('GET', '/api/me'),
  categories: (signal?: AbortSignal) => request<Category[]>('GET', '/api/categories', undefined, signal),
  budgets: (signal?: AbortSignal) => request<Budget[]>('GET', '/api/budgets', undefined, signal),
  summary: (month: string, signal?: AbortSignal) =>
    request<Summary>('GET', `/api/summary?month=${month}`, undefined, signal),
  expenses: ({ page, ...filter }: ExpenseQuery, signal?: AbortSignal) => {
    const params = new URLSearchParams({ page: String(page) })
    for (const [key, value] of Object.entries(filter)) if (value) params.set(key, value)
    return request<ExpensePage>('GET', `/api/expenses?${params}`, undefined, signal)
  },
  saveExpense: (id: string, edit: ExpenseEdit) => request<Expense>('PUT', `/api/expenses/${id}`, edit),
  deleteExpense: (id: string) => request<void>('DELETE', `/api/expenses/${id}`),
}
