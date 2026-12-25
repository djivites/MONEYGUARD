package com.moneyguard.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.moneyguard.config.MoneyGuardProperties;

/**
 * In webhook mode, tells Telegram where to send messages each time the server starts, so the
 * bot keeps working after a redeploy or after someone ran it locally in polling mode (which
 * removes the webhook). Without a public address it only logs a warning.
 */
@Component
@ConditionalOnExpression("'${moneyguard.messaging.channel:console}' == 'telegram' "
		+ "and '${moneyguard.telegram.mode:polling}' == 'webhook'")
class TelegramWebhookRegistrar {

	static final String PATH = "/api/webhooks/telegram";

	private static final Logger log = LoggerFactory.getLogger(TelegramWebhookRegistrar.class);

	private final TelegramClient client;
	private final MoneyGuardProperties.Telegram telegram;

	TelegramWebhookRegistrar(TelegramClient client, MoneyGuardProperties properties) {
		this.client = client;
		this.telegram = properties.telegram();
	}

	@EventListener(ApplicationReadyEvent.class)
	void register() {
		String url = webhookUrl(telegram.publicUrl());
		if (url == null) {
			log.warn("No public address (MONEYGUARD_PUBLIC_URL), so Telegram was not told where to send messages");
			return;
		}
		try {
			client.setWebhook(url, telegram.webhookSecret());
			log.info("Telegram will send messages to {}", url);
		}
		catch (TelegramApiException e) {
			log.warn("Could not set the Telegram webhook: {}", e.getMessage());
		}
	}

	/** {@code https://x.onrender.com/} → {@code https://x.onrender.com/api/webhooks/telegram}; Telegram needs https. */
	static String webhookUrl(String publicUrl) {
		if (publicUrl == null || !publicUrl.strip().startsWith("https://")) {
			return null;
		}
		return publicUrl.strip().replaceAll("/+$", "") + PATH;
	}
}
