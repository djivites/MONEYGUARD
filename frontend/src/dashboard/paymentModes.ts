import type { PaymentMode } from '../lib/api.ts'

export const PAYMENT_MODES: Record<PaymentMode, string> = {
  UPI: 'UPI',
  CASH: 'Cash',
  CARD: 'Card',
  NETBANKING: 'Net banking',
  WALLET: 'Wallet',
  OTHER: 'Other',
}
