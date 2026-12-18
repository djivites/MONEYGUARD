package com.moneyguard.auth;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Log in with a code from the bot, log out, and "who am I". */
@RestController
class AuthController {

	static final int ATTEMPTS_PER_WINDOW = 10;
	static final Duration WINDOW = Duration.ofMinutes(15);

	record LoginRequest(@NotBlank @Size(max = 20) String code) {
	}

	/** @param today the date in the user's time zone, so the page opens on the right month */
	record Me(String name, LocalDate today) {
	}

	private final LoginCodeService codes;
	private final RateLimiter limiter;
	private final SessionTokens tokens;
	private final SessionCookie cookie;
	private final UserRepository users;

	AuthController(LoginCodeService codes, RateLimiter limiter, SessionTokens tokens, SessionCookie cookie,
			UserRepository users) {
		this.codes = codes;
		this.limiter = limiter;
		this.tokens = tokens;
		this.cookie = cookie;
		this.users = users;
	}

	@PostMapping("/api/auth/login")
	ResponseEntity<Void> login(@Valid @RequestBody LoginRequest body, HttpServletRequest request) {
		if (!limiter.tryUse("login-try:" + request.getRemoteAddr(), ATTEMPTS_PER_WINDOW, WINDOW)) {
			throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many tries. Wait 15 minutes.");
		}
		UUID userId = codes.redeem(body.code())
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Wrong or expired code."));
		return ResponseEntity.noContent()
			.header(HttpHeaders.SET_COOKIE, cookie.holding(tokens.create(userId)).toString())
			.build();
	}

	@PostMapping("/api/auth/logout")
	ResponseEntity<Void> logout() {
		return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.cleared().toString()).build();
	}

	@GetMapping("/api/me")
	Me me(@CurrentUser UUID userId) {
		User user = users.findById(userId).orElseThrow();
		return new Me(user.getName(), LocalDate.now(ZoneId.of(user.getTimezone())));
	}
}
