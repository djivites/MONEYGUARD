package com.moneyguard.testsupport;

import java.time.Instant;
import java.util.UUID;

import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.IncomingMessage;
import com.moneyguard.messaging.MessageType;

/** Builds incoming chat messages for tests. */
public final class Messages {

	private Messages() {
	}

	public static IncomingMessage text(String chatId, String text) {
		return new IncomingMessage(ChannelType.TELEGRAM, UUID.randomUUID().toString(), chatId, "Asha", "en",
				MessageType.TEXT, text, null, null, null, Instant.now());
	}

	public static IncomingMessage text(String chatId, String externalId, String text) {
		return new IncomingMessage(ChannelType.TELEGRAM, externalId, chatId, "Asha", "en",
				MessageType.TEXT, text, null, null, null, Instant.now());
	}

	public static IncomingMessage tap(String chatId, String data, String messageRef) {
		return new IncomingMessage(ChannelType.TELEGRAM, UUID.randomUUID().toString(), chatId, "Asha", "en",
				MessageType.BUTTON_REPLY, null, null, null,
				new IncomingMessage.ButtonPress(data, "cb-" + UUID.randomUUID(), messageRef), Instant.now());
	}

	public static IncomingMessage voice(String chatId, int seconds) {
		return new IncomingMessage(ChannelType.TELEGRAM, UUID.randomUUID().toString(), chatId, "Asha", "en",
				MessageType.VOICE, null, "voice-file", seconds, null, Instant.now());
	}

	public static IncomingMessage photo(String chatId, String caption) {
		return new IncomingMessage(ChannelType.TELEGRAM, UUID.randomUUID().toString(), chatId, "Asha", "en",
				MessageType.IMAGE, caption, "photo-file", null, null, Instant.now());
	}

	/** A chat id no other test uses. */
	public static String newChatId() {
		return String.valueOf(1_000_000_000L + (long) (Math.random() * 1_000_000_000L));
	}
}
