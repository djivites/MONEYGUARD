package com.moneyguard.telegram;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** The parts of the Telegram Bot API (https://core.telegram.org/bots/api) MoneyGuard uses. */
public final class TelegramApi {

	private TelegramApi() {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Response<T>(boolean ok, T result, String description) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Update(
			@JsonProperty("update_id") long updateId,
			Message message,
			@JsonProperty("callback_query") CallbackQuery callbackQuery) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Message(
			@JsonProperty("message_id") long messageId,
			Chat chat,
			User from,
			long date,
			String text,
			String caption,
			Voice voice,
			Voice audio,
			List<PhotoSize> photo,
			Document document) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Chat(long id, String type) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record User(
			long id,
			@JsonProperty("is_bot") boolean isBot,
			@JsonProperty("first_name") String firstName,
			@JsonProperty("language_code") String languageCode) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record CallbackQuery(String id, User from, Message message, String data) {
	}

	/** Voice notes and audio files share these fields. */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Voice(
			@JsonProperty("file_id") String fileId,
			int duration,
			@JsonProperty("mime_type") String mimeType) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record PhotoSize(
			@JsonProperty("file_id") String fileId,
			int width,
			int height) {
	}

	/** Anything sent "as a file", such as an uncompressed screenshot. */
	@JsonIgnoreProperties(ignoreUnknown = true)
	public record Document(
			@JsonProperty("file_id") String fileId,
			@JsonProperty("mime_type") String mimeType) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record File(
			@JsonProperty("file_id") String fileId,
			@JsonProperty("file_path") String filePath) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	public record BotInfo(long id, String username) {
	}

	/** One button of an inline keyboard; {@code callbackData} is at most 64 bytes. */
	public record InlineButton(String text, @JsonProperty("callback_data") String callbackData) {
	}
}
