package com.moneyguard.telegram;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.moneyguard.config.MoneyGuardProperties;

/** Telegram beans exist only when Telegram is the active channel. */
@Configuration
@ConditionalOnProperty(name = "moneyguard.messaging.channel", havingValue = "telegram")
public class TelegramConfig {

	@Bean
	TelegramClient telegramClient(RestClient.Builder builder, MoneyGuardProperties properties) {
		MoneyGuardProperties.Telegram telegram = properties.telegram();
		// Long polling holds a request open for up to 30 s, so allow longer reads.
		var factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
		factory.setReadTimeout(Duration.ofSeconds(TelegramClient.POLL_TIMEOUT_SECONDS + 15));
		return new TelegramClient(builder.clone().requestFactory(factory), telegram.apiBaseUrl(),
				telegram.botToken());
	}
}
