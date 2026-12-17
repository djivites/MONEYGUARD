package com.moneyguard.telegram;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import com.moneyguard.config.MoneyGuardProperties;

/** Telegram beans exist only when Telegram is the active channel. */
@Configuration
@ConditionalOnProperty(name = "moneyguard.messaging.channel", havingValue = "telegram")
public class TelegramConfig {

	@Bean
	TelegramClient telegramClient(RestClient.Builder builder, MoneyGuardProperties properties) {
		MoneyGuardProperties.Telegram telegram = properties.telegram();
		return new TelegramClient(builder, telegram.apiBaseUrl(), telegram.botToken());
	}
}
