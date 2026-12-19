package com.moneyguard.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.moneyguard.messaging.IncomingMessage;
import com.moneyguard.messaging.MessageType;
import com.moneyguard.telegram.TelegramApi.CallbackQuery;
import com.moneyguard.telegram.TelegramApi.Chat;
import com.moneyguard.telegram.TelegramApi.Message;
import com.moneyguard.telegram.TelegramApi.PhotoSize;
import com.moneyguard.telegram.TelegramApi.Update;
import com.moneyguard.telegram.TelegramApi.User;
import com.moneyguard.telegram.TelegramApi.Voice;

class TelegramUpdateMapperTest {

	private static final User ASHA = new User(42, false, "Asha", "hi");
	private static final Chat PRIVATE = new Chat(42, "private");

	@Test
	void textMessage() {
		IncomingMessage in = map(new Update(7, message("spent 250 on lunch", null, null, PRIVATE, ASHA), null));

		assertThat(in.externalMessageId()).isEqualTo("7");
		assertThat(in.senderId()).isEqualTo("42");
		assertThat(in.senderName()).isEqualTo("Asha");
		assertThat(in.languageCode()).isEqualTo("hi");
		assertThat(in.type()).isEqualTo(MessageType.TEXT);
		assertThat(in.text()).isEqualTo("spent 250 on lunch");
	}

	@Test
	void voiceNoteAndPhotoCarryTheirFileIds() {
		IncomingMessage voice = map(new Update(8,
				message(null, new Voice("voice-file", 4, "audio/ogg"), null, PRIVATE, ASHA), null));
		assertThat(voice.type()).isEqualTo(MessageType.VOICE);
		assertThat(voice.mediaId()).isEqualTo("voice-file");
		assertThat(voice.mediaSeconds()).isEqualTo(4);

		List<PhotoSize> sizes = List.of(new PhotoSize("small", 90, 90), new PhotoSize("big", 1280, 960));
		IncomingMessage photo = map(new Update(9, message(null, null, sizes, PRIVATE, ASHA), null));
		assertThat(photo.type()).isEqualTo(MessageType.IMAGE);
		assertThat(photo.mediaId()).isEqualTo("big");
	}

	@Test
	void anImageSentAsAFileIsAPhotoButOtherFilesAreNot() {
		IncomingMessage image = map(new Update(9, file("image/png"), null));
		assertThat(image.type()).isEqualTo(MessageType.IMAGE);
		assertThat(image.mediaId()).isEqualTo("doc");
		assertThat(image.text()).isEqualTo("my share 200");
		assertThat(map(new Update(9, file("application/zip"), null)).type()).isEqualTo(MessageType.UNSUPPORTED);
	}

	private static Message file(String mimeType) {
		return new Message(1, PRIVATE, ASHA, 1765900000, null, "my share 200", null, null, null,
				new TelegramApi.Document("doc", mimeType));
	}

	@Test
	void buttonTap() {
		Message botMessage = new Message(55, PRIVATE, null, 0, "Saved", null, null, null, null, null);
		IncomingMessage tap = map(new Update(10, null, new CallbackQuery("cb-1", ASHA, botMessage, "u:abc")));

		assertThat(tap.type()).isEqualTo(MessageType.BUTTON_REPLY);
		assertThat(tap.button().data()).isEqualTo("u:abc");
		assertThat(tap.button().interactionId()).isEqualTo("cb-1");
		assertThat(tap.button().messageRef()).isEqualTo("55");
	}

	@Test
	void groupsAndBotsAreIgnored() {
		assertThat(TelegramUpdateMapper.toIncoming(
				new Update(11, message("hi", null, null, new Chat(-100, "group"), ASHA), null))).isEmpty();
		assertThat(TelegramUpdateMapper.toIncoming(
				new Update(12, message("hi", null, null, PRIVATE, new User(9, true, "bot", null)), null))).isEmpty();
		assertThat(TelegramUpdateMapper.toIncoming(new Update(13, null, null))).isEmpty();
	}

	private static IncomingMessage map(Update update) {
		return TelegramUpdateMapper.toIncoming(update).orElseThrow();
	}

	private static Message message(String text, Voice voice, List<PhotoSize> photo, Chat chat, User from) {
		return new Message(1, chat, from, 1765900000, text, null, voice, null, photo, null);
	}
}
