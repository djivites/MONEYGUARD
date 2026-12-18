package com.moneyguard.auth;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.users.UserRepository;

/**
 * One-time codes for logging in to the dashboard. The user asks the bot for a code and types it
 * on the website, which proves they own that chat. The website never asks who they are, so it
 * cannot be used to find out who has an account. A code has 32^8 (about 10^12) possible values.
 */
@Service
public class LoginCodeService {

	public static final Duration VALID_FOR = Duration.ofMinutes(5);
	static final int CODES_PER_WINDOW = 5;
	static final Duration WINDOW = Duration.ofMinutes(15);

	/** No 0/O or 1/I, which are easy to mix up. */
	private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
	private static final int LENGTH = 8;

	private final LoginCodeStore codes;
	private final RateLimiter limiter;
	private final IdentifierHasher hasher;
	private final UserRepository users;
	private final SecureRandom random = new SecureRandom();

	LoginCodeService(LoginCodeStore codes, RateLimiter limiter, IdentifierHasher hasher, UserRepository users) {
		this.codes = codes;
		this.limiter = limiter;
		this.hasher = hasher;
		this.users = users;
	}

	/** Returns a new code such as "K7QM-2XPA", or empty when the user asked for too many. */
	public Optional<String> issue(UUID userId) {
		if (!limiter.tryUse("login-code:" + userId, CODES_PER_WINDOW, WINDOW)) {
			return Optional.empty();
		}
		StringBuilder code = new StringBuilder();
		for (int i = 0; i < LENGTH; i++) {
			code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
		}
		codes.save(hash(code.toString()), userId, VALID_FOR);
		return Optional.of(code.insert(LENGTH / 2, '-').toString());
	}

	/** Uses up the code and returns its owner; empty if wrong, expired, used or the user is gone. */
	public Optional<UUID> redeem(String typed) {
		String code = typed == null ? "" : typed.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
		if (code.length() != LENGTH) {
			return Optional.empty();
		}
		return codes.take(hash(code)).filter(users::existsById);
	}

	private String hash(String code) {
		return hasher.hash("login:" + code);
	}
}
