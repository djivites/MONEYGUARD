export const BOT_NAME: string = import.meta.env.VITE_TELEGRAM_BOT ?? 'moneygaurd_bot'

/** Opens the bot's chat with the message already typed. */
export const botLink = (text?: string) =>
  `https://t.me/${BOT_NAME}${text ? `?text=${encodeURIComponent(text)}` : ''}`
