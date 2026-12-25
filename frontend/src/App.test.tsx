import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { afterEach, beforeAll, beforeEach, expect, test, vi } from 'vitest'
import App from './App.tsx'
import type { Expense } from './lib/api.ts'
import { SessionProvider } from './lib/session.tsx'

const CATEGORIES = [
  { id: 1, name: 'Food', parentId: null },
  { id: 2, name: 'Groceries', parentId: 1 },
  { id: 3, name: 'Transport', parentId: null },
]

/** A small stand-in for the backend. */
let loggedIn: boolean
let expenses: Expense[]
let calls: string[]

function json(body: unknown, status = 200) {
  return new Response(status === 204 ? null : JSON.stringify(body), { status })
}

function server(input: string, init?: RequestInit): Response {
  const url = new URL(input, 'http://test')
  const method = init?.method ?? 'GET'
  const body = init?.body ? JSON.parse(String(init.body)) : undefined
  calls.push(`${method} ${url.pathname}${url.search}`)
  if (url.pathname === '/api/auth/login') {
    if (body.code !== 'K7QM-2XPA') return json({ detail: 'Wrong or expired code.' }, 401)
    loggedIn = true
    return json(null, 204)
  }
  if (url.pathname === '/api/auth/logout') {
    loggedIn = false
    return json(null, 204)
  }
  if (url.pathname.startsWith('/api/') && !loggedIn) return json(null, 401)
  if (url.pathname === '/api/me') return json({ name: 'Asha', today: '2026-12-19' })
  if (url.pathname === '/api/categories') return json(CATEGORIES)
  if (url.pathname === '/api/budgets')
    return json([
      { name: 'Food', limit: 200, spent: 270 },
      { name: 'Transport', limit: 500, spent: 400 },
      { name: 'Total', limit: 5000, spent: 270 },
    ])
  if (url.pathname === '/api/summary') {
    const total = expenses.reduce((sum, e) => sum + e.amount, 0)
    return json({
      month: url.searchParams.get('month'),
      total,
      count: expenses.length,
      previousTotal: 1000,
      previousThrough: '2026-11-19',
      categories: total ? [{ id: 1, name: 'Food', total, count: expenses.length }] : [],
      trend: [{ month: '2026-11', total: 1000 }, { month: '2026-12', total }],
      otherCurrencies: [],
    })
  }
  if (url.pathname === '/api/expenses') return json({ items: expenses, page: 0, size: 25, total: expenses.length })
  const id = url.pathname.split('/').pop()
  if (method === 'DELETE') {
    expenses = expenses.filter((e) => e.id !== id)
    return json(null, 204)
  }
  expenses = expenses.map((e) =>
    e.id === id ? { ...e, ...body, category: CATEGORIES.find((c) => c.id === body.categoryId)!.name } : e,
  )
  return json(expenses.find((e) => e.id === id))
}

function open(path: string) {
  render(
    <MemoryRouter initialEntries={[path]}>
      <SessionProvider>
        <App />
      </SessionProvider>
    </MemoryRouter>,
  )
}

// Loads the chart library up front, so a slow computer does not make the first test time out.
beforeAll(() => import('./dashboard/Dashboard.tsx').then(() => undefined), 60_000)

beforeEach(() => {
  loggedIn = true
  calls = []
  expenses = [
    { id: 'a', amount: 250, currency: 'INR', merchant: 'swiggy', categoryId: 1, category: 'Food', date: '2026-12-18', paymentMode: 'UPI', note: '' },
    { id: 'b', amount: 20, currency: 'INR', merchant: 'tea', categoryId: 1, category: 'Food', date: '2026-12-19', paymentMode: null, note: '' },
  ]
  vi.stubGlobal('fetch', vi.fn(async (input: string, init?: RequestInit) => server(input, init)))
})

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

test('the dashboard asks for a login, then opens', async () => {
  loggedIn = false
  open('/dashboard')
  const code = await screen.findByLabelText('Login code')

  fireEvent.change(code, { target: { value: 'wrong' } })
  fireEvent.click(screen.getByRole('button', { name: 'Log in' }))
  expect(await screen.findByRole('alert')).toHaveTextContent('Wrong or expired code.')

  fireEvent.change(code, { target: { value: 'k7qm-2xpa' } })
  fireEvent.click(screen.getByRole('button', { name: 'Log in' }))
  expect(await screen.findByRole('heading', { name: 'December 2026' })).toBeInTheDocument()
})

test('shows the total, the comparison and the expenses', async () => {
  open('/dashboard')
  expect(await screen.findByText('₹270', { selector: '.total' })).toBeInTheDocument()
  expect(screen.getByText('₹730 less than you had spent by 19 Nov.')).toBeInTheDocument()
  expect(await screen.findByText('Swiggy')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Next month' })).toBeDisabled()
})

test('shows how each budget stands, only for the running month', async () => {
  open('/dashboard')
  const budgets = within(await screen.findByRole('region', { name: 'Budgets this month' }))
  expect(budgets.getByText('₹70 over')).toBeInTheDocument()
  expect(budgets.getByText('₹100 left').closest('li')).toHaveClass('budget-near')
  expect(budgets.getByText('₹4,730 left').closest('li')).toHaveClass('budget-fine')
  fireEvent.click(screen.getByRole('button', { name: 'Previous month' }))
  await waitFor(() => expect(screen.queryByRole('region', { name: 'Budgets this month' })).not.toBeInTheDocument())
})

test('the landing page shows each way to log', async () => {
  loggedIn = false
  open('/')
  expect(screen.getByText('kal 250 ka lunch swiggy se upi')).toBeInTheDocument()
  fireEvent.click(screen.getByRole('button', { name: 'Speak' }))
  expect(screen.getByText(/Save ₹80 · Auto · Cab and auto/)).toBeInTheDocument()
  expect(await screen.findByText('MoneyGuard is offline')).toBeInTheDocument()
})

test('the landing page links to the privacy page, which names who sees photos', async () => {
  loggedIn = false
  open('/')
  fireEvent.click(screen.getByRole('link', { name: 'Privacy' }))
  expect(await screen.findByRole('heading', { name: 'Privacy' })).toBeInTheDocument()
  expect(screen.getByText(/Google may use what is sent to improve its products/)).toBeInTheDocument()
  expect(screen.getByText('delete my data')).toBeInTheDocument()
})

test('changing month and category asks for the right data', async () => {
  open('/dashboard')
  fireEvent.click(await screen.findByRole('button', { name: 'Previous month' }))
  await waitFor(() => expect(calls).toContain('GET /api/summary?month=2026-11'))
  fireEvent.click(await screen.findByRole('button', { name: /^Food/ }))
  await waitFor(() =>
    expect(calls).toContain('GET /api/expenses?page=0&from=2026-11-01&to=2026-11-30&categoryId=1'),
  )
})

test('editing an expense updates the list and the total', async () => {
  open('/dashboard')
  fireEvent.click(await screen.findByRole('button', { name: 'Edit Swiggy, ₹250' }))
  const dialog = within(screen.getByRole('dialog'))
  fireEvent.change(dialog.getByLabelText(/Amount/), { target: { value: '300.5' } })
  fireEvent.change(dialog.getByLabelText('Category'), { target: { value: '2' } })
  fireEvent.click(dialog.getByRole('button', { name: 'Save' }))

  expect(await screen.findByText('₹320.50', { selector: '.total' })).toBeInTheDocument()
  expect(await screen.findByRole('cell', { name: 'Groceries' })).toBeInTheDocument()
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
})

test('deleting asks first', async () => {
  open('/dashboard')
  fireEvent.click(await screen.findByRole('button', { name: 'Edit Tea, ₹20' }))
  fireEvent.click(screen.getByRole('button', { name: 'Delete' }))
  expect(calls.some((c) => c.startsWith('DELETE'))).toBe(false)
  fireEvent.click(screen.getByRole('button', { name: 'Yes, delete' }))
  await waitFor(() => expect(screen.queryByText('Tea')).not.toBeInTheDocument())
  expect(await screen.findByText('₹250', { selector: '.total' })).toBeInTheDocument()
})

test('an ended session goes back to the login page', async () => {
  open('/dashboard')
  await screen.findByText('Swiggy')
  loggedIn = false
  fireEvent.click(screen.getByRole('button', { name: 'Previous month' }))
  expect(await screen.findByLabelText('Login code')).toBeInTheDocument()
})

test('logging out leaves the dashboard', async () => {
  open('/dashboard')
  fireEvent.click(await screen.findByRole('button', { name: 'Log out' }))
  expect(await screen.findByLabelText('Login code')).toBeInTheDocument()
})
