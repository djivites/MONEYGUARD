package com.moneyguard.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TelegramWebhookRegistrarTest {

	@Test
	void theWebhookIsThePublicAddressPlusItsPath() {
		assertThat(TelegramWebhookRegistrar.webhookUrl("https://moneyguard.onrender.com/"))
			.isEqualTo("https://moneyguard.onrender.com/api/webhooks/telegram");
		assertThat(TelegramWebhookRegistrar.webhookUrl(" https://moneyguard.onrender.com "))
			.isEqualTo("https://moneyguard.onrender.com/api/webhooks/telegram");
	}

	@Test
	void withoutAnHttpsAddressThereIsNone() {
		assertThat(TelegramWebhookRegistrar.webhookUrl(null)).isNull();
		assertThat(TelegramWebhookRegistrar.webhookUrl("")).isNull();
		assertThat(TelegramWebhookRegistrar.webhookUrl("http://localhost:8090")).isNull();
	}
}
