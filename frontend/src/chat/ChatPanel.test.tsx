import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import type { ChatHistory, ChatLine } from '../lib/api.ts'
import { SessionProvider } from '../lib/session.tsx'
import ChatPanel from './ChatPanel.tsx'

/** A small stand-in for the chat API: it saves "lunch 250" and lets Undo remove it. */
let lines: ChatLine[]
let note: string | null
let sent: unknown[]

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status })
}

function history(): Response {
  const body: ChatHistory = { lines, waiting: false, note }
  note = null
  return json(body)
}

function server(input: string, init?: RequestInit): Response {
  const url = new URL(input, 'http://test')
  const body = init?.body ? JSON.parse(String(init.body)) : undefined
  if (url.pathname === '/api/me') return json({ name: 'Asha', today: '2026-12-19' })
  if (url.pathname === '/api/chat') return history()
  if (url.pathname === '/api/chat/messages') {
    sent.push(body)
    lines = [
      ...lines,
      { id: 1, fromBot: false, text: body.text, buttons: [], at: '' },
      {
        id: 2,
        fromBot: true,
        text: '✅ Saved ₹250 · Lunch',
        buttons: [[{ id: 'u:t:1', title: '↩️ Undo' }, { id: 'c:t:1', title: '✏️ Category' }]],
        at: '',
      },
    ]
    return history()
  }
  if (url.pathname === '/api/chat/taps') {
    sent.push(body)
    lines = lines.map((l) => (l.id === body.lineId ? { ...l, text: '↩️ Removed ₹250 · Lunch', buttons: [] } : l))
    note = 'Removed'
    return history()
  }
  return json({ detail: 'Not found' }, 404)
}

beforeEach(() => {
  lines = []
  note = null
  sent = []
  Element.prototype.scrollIntoView ??= () => {}
  vi.stubGlobal('fetch', vi.fn((input: string, init?: RequestInit) => Promise.resolve(server(input, init))))
})

afterEach(() => {
  cleanup()
  vi.unstubAllGlobals()
})

function open(onActivity = vi.fn(), onClose = vi.fn()) {
  render(
    <SessionProvider>
      <ChatPanel onActivity={onActivity} onClose={onClose} />
    </SessionProvider>,
  )
  return { onActivity, onClose }
}

test('an empty chat suggests what to send, and a suggestion is sent with one tap', async () => {
  const { onActivity } = open()

  fireEvent.click(await screen.findByRole('button', { name: 'lunch 250' }))

  expect(await screen.findByText('✅ Saved ₹250 · Lunch')).toBeInTheDocument()
  expect(screen.getByText('lunch 250')).toBeInTheDocument()
  expect(sent).toEqual([{ text: 'lunch 250' }])
  expect(onActivity).toHaveBeenCalled()
})

test('typing and pressing Enter sends; the buttons under an answer work', async () => {
  open()
  const box = await screen.findByLabelText('Message to MoneyGuard')

  fireEvent.change(box, { target: { value: 'lunch 250' } })
  fireEvent.keyDown(box, { key: 'Enter' })
  fireEvent.click(await screen.findByRole('button', { name: '↩️ Undo' }))

  expect(await screen.findByText('↩️ Removed ₹250 · Lunch')).toBeInTheDocument()
  expect(screen.getByRole('status')).toHaveTextContent('Removed')
  expect(screen.queryByRole('button', { name: '↩️ Undo' })).not.toBeInTheDocument()
  expect(sent).toEqual([{ text: 'lunch 250' }, { lineId: 2, buttonId: 'u:t:1' }])
  expect(box).toHaveValue('')
})

test('Escape and the close button both close the chat', async () => {
  const { onClose } = open()
  await screen.findByLabelText('Message to MoneyGuard')

  fireEvent.keyDown(document, { key: 'Escape' })
  fireEvent.click(screen.getByRole('button', { name: 'Close the chat' }))

  await waitFor(() => expect(onClose).toHaveBeenCalledTimes(2))
})
