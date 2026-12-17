package com.moneyguard.telegram;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.moneyguard.config.MoneyGuardProperties;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.telegram.TelegramApi.Update;

/**
 * Receives Telegram updates when the bot runs on a public server (webhook mode). Telegram
 * sends the secret token chosen at setWebhook in a header; anything without it is refused.
 * Answers 200 as soon as the message is stored; processing continues in the background.
 */
@RestController
@ConditionalOnExpression("'${moneyguard.messaging.channel:console}' == 'telegram' "
		+ "and '${moneyguard.telegram.mode:polling}' == 'webhook'")
public class TelegramWebhookController {

	static final String SECRET_HEADER = "X-Telegram-Bot-Api-Secret-Token";

	private final MessageIngestService ingest;
	private final byte[] secret;

	public TelegramWebhookController(MessageIngestService ingest, MoneyGuardProperties properties) {
		String configured = properties.telegram().webhookSecret();
		if (configured == null || configured.isBlank()) {
			throw new IllegalStateException("TELEGRAM_WEBHOOK_SECRET must be set in webhook mode");
		}
		this.ingest = ingest;
		this.secret = configured.getBytes(StandardCharsets.UTF_8);
	}

	@PostMapping("/api/webhooks/telegram")
	public ResponseEntity<Void> receive(@RequestHeader(name = SECRET_HEADER, required = false) String token,
			@RequestBody Update update) {
		if (token == null || !MessageDigest.isEqual(secret, token.getBytes(StandardCharsets.UTF_8))) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		}
		TelegramUpdateMapper.toIncoming(update).ifPresent(ingest::ingest);
		return ResponseEntity.ok().build();
	}
}
