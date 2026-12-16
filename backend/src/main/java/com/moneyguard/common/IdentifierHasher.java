package com.moneyguard.common;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.moneyguard.config.MoneyGuardProperties;

/**
 * Hashes Telegram chat ids (and any other personal identifier) with HMAC-SHA256 so they are never stored in
 * plain text (PRD section 12). The same input always gives the same hash, so it can
 * still be used for lookups.
 */
@Component
public class IdentifierHasher {

	private static final String ALGORITHM = "HmacSHA256";

	private final SecretKeySpec key;

	public IdentifierHasher(MoneyGuardProperties properties) {
		String secret = properties.hashing().secret();
		if (secret == null || secret.isBlank()) {
			throw new IllegalStateException("moneyguard.hashing.secret must be set");
		}
		this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), ALGORITHM);
	}

	/** Returns the lowercase hex HMAC of the identifier after removing spaces, dashes and a leading '+'. */
	public String hash(String identifier) {
		if (identifier == null || identifier.isBlank()) {
			throw new IllegalArgumentException("identifier must not be blank");
		}
		String normalized = identifier.replaceAll("[\\s-]", "").replaceFirst("^\\+", "");
		try {
			Mac mac = Mac.getInstance(ALGORITHM);
			mac.init(key);
			return HexFormat.of().formatHex(mac.doFinal(normalized.getBytes(StandardCharsets.UTF_8)));
		}
		catch (NoSuchAlgorithmException | InvalidKeyException e) {
			throw new IllegalStateException("HMAC-SHA256 unavailable", e);
		}
	}
}
