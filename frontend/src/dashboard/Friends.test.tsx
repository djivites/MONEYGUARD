import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import type { Friend } from '../lib/api.ts'
import Friends from './Friends.tsx'

const rahul: Friend = {
  id: 1,
  name: 'Rahul',
  balance: 300,
  recent: [{ what: 'lunch', amount: 300, date: '2026-12-20', kind: 'SPLIT' }],
}
const priya: Friend = {
  id: 2,
  name: 'Priya',
  balance: -80,
  recent: [{ what: 'auto', amount: -80, date: '2026-12-21', kind: 'SPLIT' }],
}
const sam: Friend = { id: 3, name: 'Sam', balance: 0, recent: [] }

let sent: { url: string; body: unknown }[]

beforeEach(() => {
  sent = []
  vi.stubGlobal(
    'fetch',
    vi.fn((url: string, init?: RequestInit) => {
      const body = JSON.parse(String(init?.body))
      sent.push({ url, body })
      return Promise.resolve(
        body.amount > 300
          ? new Response(JSON.stringify({ detail: 'Rahul owes you only ₹300.' }), { status: 400 })
          : new Response(JSON.stringify({ ...rahul, balance: 300 - body.amount }), { status: 200 }),
      )
    }),
  )
})

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

test('each friend says in words which way the money goes', () => {
  render(<Friends friends={[rahul, priya, sam]} onChanged={vi.fn()} />)

  expect(screen.getByText('owes you ₹300')).toBeInTheDocument()
  expect(screen.getByText('you owe ₹80')).toBeInTheDocument()
  expect(screen.getByText('all even')).toBeInTheDocument()
  expect(screen.getByText('Lunch: Rahul owes you ₹300')).toBeInTheDocument()
  expect(screen.getByText('Altogether you are owed ₹220.')).toBeInTheDocument()
  expect(screen.getAllByRole('button', { name: /^Settle/ })).toHaveLength(2)
})

test('settling fills in what is owed and tells the dashboard', async () => {
  const onChanged = vi.fn()
  render(<Friends friends={[rahul]} onChanged={onChanged} />)

  fireEvent.click(screen.getByRole('button', { name: 'Settle with Rahul' }))
  const amount = screen.getByLabelText('Rahul paid you (₹)')
  expect(amount).toHaveValue(300)
  fireEvent.change(amount, { target: { value: '100' } })
  fireEvent.click(screen.getByRole('button', { name: 'Save' }))

  await waitFor(() => expect(onChanged).toHaveBeenCalled())
  expect(sent).toEqual([{ url: '/api/friends/1/payments', body: { amount: 100 } }])
})

test('a refused payment says why and keeps the dialog open', async () => {
  const onChanged = vi.fn()
  render(<Friends friends={[rahul]} onChanged={onChanged} />)

  fireEvent.click(screen.getByRole('button', { name: 'Settle with Rahul' }))
  const amount = screen.getByLabelText('Rahul paid you (₹)')
  amount.removeAttribute('max')
  fireEvent.change(amount, { target: { value: '500' } })
  fireEvent.click(screen.getByRole('button', { name: 'Save' }))

  expect(await screen.findByRole('alert')).toHaveTextContent('Rahul owes you only ₹300.')
  expect(onChanged).not.toHaveBeenCalled()
})

test('with no friends yet it shows what to send', () => {
  render(<Friends friends={[]} onChanged={vi.fn()} />)

  expect(screen.getByText(/only your share counts as spending/)).toBeInTheDocument()
})
