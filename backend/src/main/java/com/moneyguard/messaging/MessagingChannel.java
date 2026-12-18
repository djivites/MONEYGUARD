package com.moneyguard.messaging;

import java.util.List;

/**
 * A chat channel MoneyGuard talks through. Telegram and the local console each implement
 * this, so the agents never depend on one provider.
 */
public interface MessagingChannel {

	ChannelType type();

	/**
	 * Sends a message with optional rows of buttons.
	 *
	 * @return a reference to the sent message, for {@link #edit}
	 */
	String send(String recipientId, String text, List<List<ReplyButton>> buttonRows);

	default String send(String recipientId, String text) {
		return send(recipientId, text, List.of());
	}

	/** Replaces a sent message's text and buttons; empty rows remove the buttons. */
	void edit(String recipientId, String messageRef, String text, List<List<ReplyButton>> buttonRows);

	/** Confirms a button tap (stops the loading indicator), with an optional short toast. */
	void acknowledge(String interactionId, String toast);

	MediaFile downloadMedia(String mediaId);
}
