package com.moneyguard.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Application settings bound from the {@code moneyguard.*} keys. */
@ConfigurationProperties("moneyguard")
public record MoneyGuardProperties(Hashing hashing, Messaging messaging, Cors cors) {

	/** Secret for HMAC-hashing chat ids. */
	public record Hashing(String secret) {
	}

	/** Which chat channel is active: console (log only) or telegram. */
	public record Messaging(String channel) {
	}

	public record Cors(List<String> allowedOrigins) {
	}
}
