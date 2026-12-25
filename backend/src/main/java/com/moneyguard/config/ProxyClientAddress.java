package com.moneyguard.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;

/**
 * When the website is hosted on Vercel, its /api calls reach this server through Vercel, so the
 * connection comes from Vercel and not from the visitor. Vercel sends the visitor's address in
 * X-Forwarded-For and a secret header ({@link #HEADER}) that it always overwrites, so a visitor
 * cannot fake it. Only when that secret matches is the visitor's address used (for login limits);
 * otherwise nothing changes. Without a configured secret this filter does nothing.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class ProxyClientAddress extends OncePerRequestFilter {

	static final String HEADER = "X-MoneyGuard-Proxy";

	private final byte[] secret;

	ProxyClientAddress(@Value("${moneyguard.web.proxy-secret:}") String secret) {
		this.secret = secret == null || secret.isBlank() ? null : secret.strip().getBytes(StandardCharsets.UTF_8);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String visitor = fromTrustedProxy(request) ? visitorAddress(request) : null;
		if (visitor == null) {
			chain.doFilter(request, response);
			return;
		}
		chain.doFilter(new HttpServletRequestWrapper(request) {
			@Override
			public String getRemoteAddr() {
				return visitor;
			}
		}, response);
	}

	private boolean fromTrustedProxy(HttpServletRequest request) {
		String sent = request.getHeader(HEADER);
		return secret != null && sent != null
				&& MessageDigest.isEqual(secret, sent.strip().getBytes(StandardCharsets.UTF_8));
	}

	/** The first X-Forwarded-For entry is the one Vercel wrote; proxies after it only add to the end. */
	static String visitorAddress(HttpServletRequest request) {
		String forwarded = request.getHeader("X-Forwarded-For");
		String first = forwarded == null ? null : forwarded.split(",")[0].strip();
		if (first == null || first.isEmpty()) {
			first = request.getHeader("X-Real-IP");
		}
		// An address is digits, hex letters, dots and colons; anything else is not trusted.
		return first != null && first.matches("[0-9A-Fa-f:.]{2,45}") ? first.strip() : null;
	}
}
