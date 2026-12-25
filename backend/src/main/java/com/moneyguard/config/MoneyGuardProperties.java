package com.moneyguard.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Application settings bound from the {@code moneyguard.*} keys. */
@ConfigurationProperties("moneyguard")
public record MoneyGuardProperties(Hashing hashing, Encryption encryption, Messaging messaging, Cors cors,
		Telegram telegram) {

	/** Secret for HMAC-hashing chat ids. */
	public record Hashing(String secret) {
	}

	/** Base64 AES-256 key for encrypted columns. */
	public record Encryption(String key) {
	}

	/** Which chat channel is active: console (log only) or telegram. */
	public record Messaging(String channel) {
	}

	public record Cors(List<String> allowedOrigins) {
	}

	/**
	 * @param mode      polling (the app fetches messages; for local development) or
	 *                  webhook (Telegram posts to /api/webhooks/telegram; for a public server)
	 * @param publicUrl the server's public https address; in webhook mode it is given to Telegram
	 *                  at startup
	 */
	public record Telegram(String botToken, String webhookSecret, String mode, String apiBaseUrl, String publicUrl) {
	}
}
