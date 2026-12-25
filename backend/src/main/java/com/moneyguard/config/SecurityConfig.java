package com.moneyguard.config;

import java.util.List;
import java.util.UUID;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.moneyguard.auth.SessionCookie;
import com.moneyguard.auth.SessionTokens;
import com.moneyguard.users.UserRepository;

import jakarta.servlet.DispatcherType;

/**
 * Stateless API security. Health checks, logging in and chat webhooks are public (webhooks are
 * authenticated by their provider's secret instead). The rest of /api needs the session cookie
 * from {@link SessionCookie}; the website's own files are public. No CSRF token is needed because that cookie is SameSite=Strict.
 */
@Configuration
public class SecurityConfig {

	@Bean
	SecurityFilterChain apiSecurity(HttpSecurity http, JwtDecoder decoder, UserRepository users) throws Exception {
		HttpStatusEntryPoint unauthorized = new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED);
		http.csrf(csrf -> csrf.disable())
			.cors(Customizer.withDefaults())
			.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.httpBasic(b -> b.disable())
			.formLogin(f -> f.disable())
			.logout(l -> l.disable())
			.oauth2ResourceServer(o -> o
				.bearerTokenResolver(SessionCookie::tokenFrom)
				.authenticationEntryPoint(unauthorized)
				.jwt(jwt -> jwt.decoder(decoder).jwtAuthenticationConverter(token -> {
					// After "delete my data" the token is still validly signed, but must stop working.
					if (!users.existsById(UUID.fromString(token.getSubject()))) {
						throw new InvalidBearerTokenException("Unknown user");
					}
					return new JwtAuthenticationToken(token, List.of());
				})))
			.exceptionHandling(e -> e.authenticationEntryPoint(unauthorized))
			.authorizeHttpRequests(auth -> auth
				.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
				.requestMatchers("/actuator/health/**", "/actuator/info", "/api/webhooks/**", "/api/auth/**")
				.permitAll()
				.requestMatchers("/api/**", "/actuator/**").authenticated()
				// The website's files (its pages, scripts and pictures) are public; its data comes from /api.
				.anyRequest().permitAll());
		return http.build();
	}

	@Bean
	JwtDecoder sessionTokenDecoder(SessionTokens tokens) {
		return tokens::read;
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(MoneyGuardProperties properties) {
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(properties.cors().allowedOrigins());
		cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		cors.setAllowedHeaders(List.of("Authorization", "Content-Type"));
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", cors);
		return source;
	}
}
