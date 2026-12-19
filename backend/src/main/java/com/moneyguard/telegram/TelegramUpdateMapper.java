package com.moneyguard.telegram;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.IncomingMessage;
import com.moneyguard.messaging.MessageType;
import com.moneyguard.telegram.TelegramApi.CallbackQuery;
import com.moneyguard.telegram.TelegramApi.Message;
import com.moneyguard.telegram.TelegramApi.PhotoSize;
import com.moneyguard.telegram.TelegramApi.Update;

/**
 * Turns a Telegram update into an {@link IncomingMessage}. Only private chats with people are
 * accepted; groups, channels and other bots are ignored. The update id is unique per bot, so
 * it is the de-duplication key.
 */
public final class TelegramUpdateMapper {

	private TelegramUpdateMapper() {
	}

	public static Optional<IncomingMessage> toIncoming(Update update) {
		String externalId = String.valueOf(update.updateId());
		if (update.message() != null) {
			return fromMessage(externalId, update.message());
		}
		if (update.callbackQuery() != null) {
			return fromButtonTap(externalId, update.callbackQuery());
		}
		return Optional.empty();
	}

	private static Optional<IncomingMessage> fromMessage(String externalId, Message m) {
		if (m.chat() == null || !"private".equals(m.chat().type()) || m.from() == null || m.from().isBot()) {
			return Optional.empty();
		}
		MessageType type;
		String text = m.text();
		String mediaId = null;
		Integer mediaSeconds = null;
		if (m.text() != null) {
			type = MessageType.TEXT;
		}
		else if (m.voice() != null || m.audio() != null) {
			type = MessageType.VOICE;
			TelegramApi.Voice voice = m.voice() != null ? m.voice() : m.audio();
			mediaId = voice.fileId();
			mediaSeconds = voice.duration();
		}
		else if (m.photo() != null && !m.photo().isEmpty()) {
			type = MessageType.IMAGE;
			mediaId = largest(m.photo()).fileId();
			text = m.caption();
		}
		else if (m.document() != null && m.document().mimeType() != null
				&& m.document().mimeType().startsWith("image/")) {
			type = MessageType.IMAGE;
			mediaId = m.document().fileId();
			text = m.caption();
		}
		else {
			type = MessageType.UNSUPPORTED;
		}
		return Optional.of(new IncomingMessage(ChannelType.TELEGRAM, externalId, String.valueOf(m.chat().id()),
				m.from().firstName(), m.from().languageCode(), type, text, mediaId, mediaSeconds, null,
				Instant.ofEpochSecond(m.date())));
	}

	private static Optional<IncomingMessage> fromButtonTap(String externalId, CallbackQuery cb) {
		Message source = cb.message();
		if (source == null || source.chat() == null || cb.data() == null || cb.from() == null) {
			return Optional.empty();
		}
		var press = new IncomingMessage.ButtonPress(cb.data(), cb.id(), String.valueOf(source.messageId()));
		return Optional.of(new IncomingMessage(ChannelType.TELEGRAM, externalId, String.valueOf(source.chat().id()),
				cb.from().firstName(), cb.from().languageCode(), MessageType.BUTTON_REPLY, null, null, null, press,
				Instant.now()));
	}

	/** Telegram sends several sizes of a photo; the last is the largest. */
	private static PhotoSize largest(List<PhotoSize> sizes) {
		return sizes.getLast();
	}
}
