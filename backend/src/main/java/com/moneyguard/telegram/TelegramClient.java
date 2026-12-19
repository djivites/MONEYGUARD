package com.moneyguard.telegram;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.moneyguard.telegram.TelegramApi.BotInfo;
import com.moneyguard.telegram.TelegramApi.InlineButton;
import com.moneyguard.telegram.TelegramApi.Response;
import com.moneyguard.telegram.TelegramApi.Update;

/**
 * Thin client for the Telegram Bot API. The token is part of every URL, so every error
 * is rethrown as {@link TelegramApiException} with the token removed.
 */
public class TelegramClient {

	/** Long-poll wait in seconds; Telegram holds getUpdates open until a message arrives. */
	public static final int POLL_TIMEOUT_SECONDS = 30;

	private final RestClient rest;
	private final String apiBase;
	private final String fileBase;
	private final String token;

	public TelegramClient(RestClient.Builder builder, String baseUrl, String token) {
		if (token == null || token.isBlank()) {
			throw new IllegalStateException("TELEGRAM_BOT_TOKEN is not set");
		}
		this.rest = builder.build();
		this.apiBase = baseUrl + "/bot" + token + "/";
		this.fileBase = baseUrl + "/file/bot" + token + "/";
		this.token = token;
	}

	public BotInfo getMe() {
		return call("getMe", Map.of(), new ParameterizedTypeReference<Response<BotInfo>>() { });
	}

	/** Waits up to {@link #POLL_TIMEOUT_SECONDS} for new updates after {@code offset}. */
	public List<Update> getUpdates(long offset) {
		Map<String, Object> body = Map.of(
				"offset", offset,
				"timeout", POLL_TIMEOUT_SECONDS,
				"allowed_updates", List.of("message", "callback_query"));
		return call("getUpdates", body, new ParameterizedTypeReference<Response<List<Update>>>() { });
	}

	/** Polling and webhooks exclude each other; polling mode removes any webhook first. */
	public void deleteWebhook() {
		call("deleteWebhook", Map.of(), new ParameterizedTypeReference<Response<Boolean>>() { });
	}

	public void setWebhook(String url, String secretToken) {
		call("setWebhook", Map.of(
				"url", url,
				"secret_token", secretToken,
				"allowed_updates", List.of("message", "callback_query")),
				new ParameterizedTypeReference<Response<Boolean>>() { });
	}

	/** Sends a message and returns its message id. */
	public long sendMessage(long chatId, String text, List<List<InlineButton>> keyboard) {
		Map<String, Object> body = new HashMap<>();
		body.put("chat_id", chatId);
		body.put("text", text);
		if (keyboard != null && !keyboard.isEmpty()) {
			body.put("reply_markup", Map.of("inline_keyboard", keyboard));
		}
		return call("sendMessage", body, new ParameterizedTypeReference<Response<TelegramApi.Message>>() { })
			.messageId();
	}

	/** Replaces a sent message's text and buttons; an empty keyboard removes the buttons. */
	public void editMessage(long chatId, long messageId, String text, List<List<InlineButton>> keyboard) {
		Map<String, Object> body = new HashMap<>();
		body.put("chat_id", chatId);
		body.put("message_id", messageId);
		body.put("text", text);
		body.put("reply_markup", Map.of("inline_keyboard", keyboard == null ? List.of() : keyboard));
		try {
			call("editMessageText", body, new ParameterizedTypeReference<Response<Object>>() { });
		}
		catch (TelegramApiException e) {
			// Tapping the same button twice: the message already looks as wanted.
			if (!e.getMessage().contains("message is not modified")) {
				throw e;
			}
		}
	}

	/** Stops the button's loading spinner, optionally showing a short toast. */
	public void answerCallback(String callbackId, String toast) {
		Map<String, Object> body = new HashMap<>();
		body.put("callback_query_id", callbackId);
		if (toast != null) {
			body.put("text", toast);
		}
		call("answerCallbackQuery", body, new ParameterizedTypeReference<Response<Boolean>>() { });
	}

	/** A downloaded file; {@code path} is Telegram's path, whose extension tells the format. */
	public record DownloadedFile(byte[] bytes, String path) {
	}

	public DownloadedFile downloadFile(String fileId) {
		TelegramApi.File file = call("getFile", Map.of("file_id", fileId),
				new ParameterizedTypeReference<Response<TelegramApi.File>>() { });
		try {
			byte[] bytes = rest.get().uri(fileBase + file.filePath()).retrieve().body(byte[].class);
			return new DownloadedFile(bytes, file.filePath());
		}
		catch (RestClientException e) {
			throw new TelegramApiException("Download failed: " + redact(e.getMessage()));
		}
	}

	private <T> T call(String method, Map<String, ?> body, ParameterizedTypeReference<Response<T>> type) {
		Response<T> response;
		try {
			response = rest.post()
				.uri(apiBase + method)
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.body(type);
		}
		catch (RestClientResponseException e) {
			throw new TelegramApiException(method + " failed: HTTP " + e.getStatusCode().value() + " "
					+ redact(e.getResponseBodyAsString()));
		}
		catch (RestClientException e) {
			throw new TelegramApiException(method + " failed: " + redact(e.getMessage()));
		}
		if (response == null || !response.ok()) {
			throw new TelegramApiException(method + " failed: "
					+ (response == null ? "empty response" : redact(response.description())));
		}
		return response.result();
	}

	private String redact(String text) {
		return text == null ? "" : text.replace(token, "<token>");
	}
}
