/** ₹1,50,000 or ₹99.50: paise only when there are any, grouped the Indian way. */
export function money(amount: number, currency = 'INR'): string {
  return new Intl.NumberFormat('en-IN', {
    style: 'currency',
    currency,
    minimumFractionDigits: Number.isInteger(amount) ? 0 : 2,
    maximumFractionDigits: 2,
  }).format(amount)
}

/** Short form for chart labels: ₹950, ₹12.5K, ₹1.5L, ₹2Cr. */
export function shortMoney(amount: number): string {
  for (const [size, unit] of [[1e7, 'Cr'], [1e5, 'L'], [1e3, 'K']] as const) {
    // Just below a unit, such as 99,960, would round to "100K"; the larger unit takes it instead.
    if (amount >= size * 0.9995) return `₹${Math.round(amount / (size / 10)) / 10}${unit}`
  }
  return `₹${Math.round(amount)}`
}

// Dates arrive as plain yyyy-MM-dd; reading them as UTC and printing in UTC keeps the day unchanged.
const utc = (day: string) => new Date(`${day}T00:00:00Z`)

export const dayLabel = (day: string) =>
  utc(day).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', timeZone: 'UTC' })

export const monthLabel = (month: string, style: 'long' | 'short' = 'long') =>
  utc(`${month}-01`).toLocaleDateString('en-IN', {
    month: style,
    year: style === 'long' ? 'numeric' : undefined,
    timeZone: 'UTC',
  })

/** Moves a yyyy-MM month by a number of months. */
export function addMonths(month: string, by: number): string {
  const date = utc(`${month}-01`)
  date.setUTCMonth(date.getUTCMonth() + by)
  return date.toISOString().slice(0, 7)
}

/** Last day of a yyyy-MM month, as yyyy-MM-dd. */
export function monthEnd(month: string): string {
  const date = utc(`${addMonths(month, 1)}-01`)
  date.setUTCDate(0)
  return date.toISOString().slice(0, 10)
}

export const capitalize = (text: string) => text.charAt(0).toUpperCase() + text.slice(1)
