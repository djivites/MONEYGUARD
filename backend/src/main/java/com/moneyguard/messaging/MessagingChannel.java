package com.moneyguard.messaging;

import java.util.List;

/**
 * Outbound side of a chat channel. Telegram and the local console each
 * implement this, so the rest of the app never depends on one provider.
 */
public interface MessagingChannel {

	ChannelType type();

	void sendText(String recipientId, String text);

	void sendButtons(String recipientId, String text, List<ReplyButton> buttons);

	MediaFile downloadMedia(String mediaId);
}
