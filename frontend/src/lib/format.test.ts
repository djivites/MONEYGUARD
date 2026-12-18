import { expect, test } from 'vitest'
import { addMonths, dayLabel, money, monthEnd, monthLabel, shortMoney } from './format.ts'

test('money uses Indian grouping and shows paise only when needed', () => {
  expect(money(150000)).toBe('₹1,50,000')
  expect(money(99.5)).toBe('₹99.50')
  expect(money(12, 'USD')).toBe('$12')
})

test('short money for chart labels', () => {
  expect([0, 950, 12500, 99960, 150000, 20000000].map(shortMoney)).toEqual([
    '₹0', '₹950', '₹12.5K', '₹1L', '₹1.5L', '₹2Cr',
  ])
})

test('months roll over year ends and leap days', () => {
  expect(addMonths('2026-01', -1)).toBe('2025-12')
  expect(addMonths('2026-12', 1)).toBe('2027-01')
  expect(monthEnd('2028-02')).toBe('2028-02-29')
  expect(monthEnd('2026-12')).toBe('2026-12-31')
  expect(monthLabel('2026-12')).toBe('December 2026')
  expect(dayLabel('2026-12-01')).toBe('1 Dec')
})
