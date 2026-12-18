package com.moneyguard.auth;

import java.time.Duration;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * The login cookie. HttpOnly keeps it out of reach of page scripts; SameSite=Strict means other
 * sites cannot make the browser send it, which is why the API needs no separate CSRF token.
 */
@Component
public class SessionCookie {

	public static final String NAME = "mg_session";

	private final AuthProperties properties;

	SessionCookie(AuthProperties properties) {
		this.properties = properties;
	}

	ResponseCookie holding(String token) {
		return build(token, properties.sessionLength());
	}

	ResponseCookie cleared() {
		return build("", Duration.ZERO);
	}

	/** The token, or null. Only the dashboard API reads it, so a stale cookie cannot block logging in. */
	public static String tokenFrom(HttpServletRequest request) {
		String path = request.getRequestURI();
		if (!path.startsWith("/api/") || path.startsWith("/api/auth/") || path.startsWith("/api/webhooks/")) {
			return null;
		}
		Cookie cookie = WebUtils.getCookie(request, NAME);
		return cookie == null || cookie.getValue().isBlank() ? null : cookie.getValue();
	}

	private ResponseCookie build(String value, Duration maxAge) {
		return ResponseCookie.from(NAME, value)
			.httpOnly(true)
			.secure(properties.cookieSecure())
			.sameSite("Strict")
			.path("/api")
			.maxAge(maxAge)
			.build();
	}
}
