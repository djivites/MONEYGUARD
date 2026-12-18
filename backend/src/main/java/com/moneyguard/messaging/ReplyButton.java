package com.moneyguard.messaging;

/**
 * A one-tap reply button.
 *
 * @param id    returned to us when tapped; at most 64 bytes on Telegram
 * @param title text on the button; keep it short
 */
public record ReplyButton(String id, String title) {
}
