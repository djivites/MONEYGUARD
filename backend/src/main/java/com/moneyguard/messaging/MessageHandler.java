package com.moneyguard.messaging;

import java.util.UUID;

/** Decides what to do with one received message (routing, extraction, replies). */
public interface MessageHandler {

	void handle(Context context);

	/**
	 * @param messageId id of the stored {@link InboundMessage}, for audit references
	 * @param userId    the sender's account
	 */
	record Context(long messageId, UUID userId, IncomingMessage message) {
	}
}
