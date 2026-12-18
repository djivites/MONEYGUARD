package com.moneyguard.auth;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Dashboard login settings ({@code moneyguard.auth.*}).
 *
 * @param jwtSecret     signs session tokens; at least 32 characters
 * @param sessionLength how long a login lasts
 * @param cookieSecure  send the session cookie over HTTPS only (browsers also allow localhost)
 * @param dashboardUrl  where the bot tells users to enter their code
 */
@ConfigurationProperties("moneyguard.auth")
public record AuthProperties(String jwtSecret, @DefaultValue("7d") Duration sessionLength,
		@DefaultValue("true") boolean cookieSecure, @DefaultValue("http://localhost:5173") String dashboardUrl) {
}
