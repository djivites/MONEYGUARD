package com.moneyguard.messaging;

import java.time.Instant;

/**
 * A chat message normalized from any channel.
 *
 * @param externalMessageId provider's unique id for this event, used for de-duplication (FR-13)
 * @param senderId          chat id to reply to; stored only hashed (lookup) and encrypted (replies)
 * @param senderName        first name shown in the chat app, may be null
 * @param languageCode      sender's app language such as "en" or "hi", may be null
 * @param text              message text or photo caption, may be null
 * @param mediaId           provider file id for voice notes and photos, may be null
 * @param mediaSeconds      length of a voice note, null for everything else
 * @param button            set when the user tapped one of our buttons
 */
public record IncomingMessage(
		ChannelType channel,
		String externalMessageId,
		String senderId,
		String senderName,
		String languageCode,
		MessageType type,
		String text,
		String mediaId,
		Integer mediaSeconds,
		ButtonPress button,
		Instant receivedAt) {

	/** The same message with its voice note replaced by what was said. */
	public IncomingMessage withText(String spoken) {
		return new IncomingMessage(channel, externalMessageId, senderId, senderName, languageCode, type, spoken, mediaId,
				mediaSeconds, button, receivedAt);
	}

	/**
	 * @param data          the button's id (callback data), e.g. "u:&lt;transaction id&gt;"
	 * @param interactionId id used to acknowledge the tap
	 * @param messageRef    the bot message the button belongs to, so it can be edited
	 */
	public record ButtonPress(String data, String interactionId, String messageRef) {
	}
}
