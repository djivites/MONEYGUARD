package com.moneyguard.auth;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

/** Creates and checks the signed tokens that keep a user logged in to the dashboard. */
@Component
public class SessionTokens {

	private static final String ISSUER = "moneyguard";

	private final JwtEncoder encoder;
	private final JwtDecoder decoder;
	private final AuthProperties properties;

	SessionTokens(AuthProperties properties) {
		String secret = properties.jwtSecret();
		if (secret == null || secret.length() < 32) {
			throw new IllegalStateException("MONEYGUARD_JWT_SECRET must be set to at least 32 characters");
		}
		SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
		NimbusJwtDecoder nimbus = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
		nimbus.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
		this.decoder = nimbus;
		this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
		this.properties = properties;
	}

	public String create(UUID userId) {
		return create(userId, Instant.now());
	}

	String create(UUID userId, Instant now) {
		JwtClaimsSet claims = JwtClaimsSet.builder()
			.issuer(ISSUER)
			.subject(userId.toString())
			.issuedAt(now)
			.expiresAt(now.plus(properties.sessionLength()))
			.build();
		return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
			.getTokenValue();
	}

	/** @throws org.springframework.security.oauth2.jwt.JwtException if forged, expired or malformed */
	public Jwt read(String token) {
		return decoder.decode(token);
	}
}
