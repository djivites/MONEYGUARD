package com.moneyguard.telegram;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MediaFile;
import com.moneyguard.messaging.MessagingChannel;
import com.moneyguard.messaging.ReplyButton;
import com.moneyguard.telegram.TelegramApi.InlineButton;

/** Sends MoneyGuard replies through the Telegram Bot API. */
@Component
@ConditionalOnProperty(name = "moneyguard.messaging.channel", havingValue = "telegram")
public class TelegramMessagingChannel implements MessagingChannel {

	private final TelegramClient client;

	public TelegramMessagingChannel(TelegramClient client) {
		this.client = client;
	}

	@Override
	public ChannelType type() {
		return ChannelType.TELEGRAM;
	}

	@Override
	public String send(String recipientId, String text, List<List<ReplyButton>> buttonRows) {
		return String.valueOf(client.sendMessage(Long.parseLong(recipientId), text, keyboard(buttonRows)));
	}

	@Override
	public void edit(String recipientId, String messageRef, String text, List<List<ReplyButton>> buttonRows) {
		client.editMessage(Long.parseLong(recipientId), Long.parseLong(messageRef), text, keyboard(buttonRows));
	}

	@Override
	public void acknowledge(String interactionId, String toast) {
		client.answerCallback(interactionId, toast);
	}

	@Override
	public MediaFile downloadMedia(String mediaId) {
		TelegramClient.DownloadedFile file = client.downloadFile(mediaId);
		return new MediaFile(file.bytes(), mimeType(file.path()));
	}

	static List<List<InlineButton>> keyboard(List<List<ReplyButton>> rows) {
		if (rows == null) {
			return List.of();
		}
		return rows.stream()
			.map(row -> row.stream().map(b -> new InlineButton(b.title(), b.id())).toList())
			.toList();
	}

	static String mimeType(String path) {
		String lower = path == null ? "" : path.toLowerCase();
		if (lower.endsWith(".oga") || lower.endsWith(".ogg")) {
			return "audio/ogg";
		}
		if (lower.endsWith(".mp3")) {
			return "audio/mpeg";
		}
		if (lower.endsWith(".m4a")) {
			return "audio/mp4";
		}
		if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
			return "image/jpeg";
		}
		if (lower.endsWith(".png")) {
			return "image/png";
		}
		if (lower.endsWith(".webp")) {
			return "image/webp";
		}
		if (lower.endsWith(".heic")) {
			return "image/heic";
		}
		return "application/octet-stream";
	}
}
