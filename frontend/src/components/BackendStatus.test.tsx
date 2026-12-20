import { render, screen } from '@testing-library/react'
import { afterEach, expect, test, vi } from 'vitest'
import BackendStatus from './BackendStatus.tsx'

afterEach(() => vi.unstubAllGlobals())

function mockFetch(response: Promise<Response>) {
  vi.stubGlobal('fetch', vi.fn(() => response))
}

test('shows up when the health check passes', async () => {
  mockFetch(Promise.resolve(new Response(JSON.stringify({ status: 'UP' }), { status: 200 })))
  render(<BackendStatus />)
  expect(await screen.findByText('MoneyGuard is online')).toBeInTheDocument()
})

test('shows unreachable when the request fails', async () => {
  mockFetch(Promise.reject(new TypeError('network')))
  render(<BackendStatus />)
  expect(await screen.findByText('MoneyGuard is offline')).toBeInTheDocument()
})
