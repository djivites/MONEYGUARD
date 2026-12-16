package com.moneyguard.messaging;

import java.time.Instant;

/**
 * A chat message normalized from any channel.
 *
 * @param externalMessageId provider's message id, used for de-duplication (FR-13)
 * @param senderId          Telegram chat id; hash it before storing
 * @param text              message text, or null for media
 * @param mediaId           provider media id for voice notes and photos
 * @param buttonPayload     id of the tapped reply button, if any
 */
public record IncomingMessage(
		ChannelType channel,
		String externalMessageId,
		String senderId,
		MessageType type,
		String text,
		String mediaId,
		String buttonPayload,
		Instant receivedAt) {
}
