package com.moneyguard.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.moneyguard.messaging.ReplyButton;
import com.moneyguard.telegram.TelegramApi.InlineButton;

class TelegramMessagingChannelTest {

	@Test
	void buttonRowsBecomeAnInlineKeyboard() {
		var rows = List.of(
				List.of(new ReplyButton("u:1", "Undo"), new ReplyButton("c:1", "Category")),
				List.of(new ReplyButton("x", "Cancel")));

		assertThat(TelegramMessagingChannel.keyboard(rows)).containsExactly(
				List.of(new InlineButton("Undo", "u:1"), new InlineButton("Category", "c:1")),
				List.of(new InlineButton("Cancel", "x")));
		assertThat(TelegramMessagingChannel.keyboard(null)).isEmpty();
	}

	@Test
	void mediaTypeComesFromTheFileExtension() {
		assertThat(TelegramMessagingChannel.mimeType("voice/file_3.oga")).isEqualTo("audio/ogg");
		assertThat(TelegramMessagingChannel.mimeType("photos/file_9.jpg")).isEqualTo("image/jpeg");
		assertThat(TelegramMessagingChannel.mimeType(null)).isEqualTo("application/octet-stream");
	}
}
