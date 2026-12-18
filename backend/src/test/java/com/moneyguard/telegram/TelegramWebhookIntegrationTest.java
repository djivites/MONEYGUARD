package com.moneyguard.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.moneyguard.IntegrationTest;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.InboundMessageRepository;

@IntegrationTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
		"moneyguard.messaging.channel=telegram",
		"moneyguard.telegram.mode=webhook",
		"moneyguard.telegram.bot-token=123:test-token",
		"moneyguard.telegram.webhook-secret=s3cret" })
class TelegramWebhookIntegrationTest {

	private static final String UPDATE = """
			{"update_id": 900001, "message": {"message_id": 1, "date": 1765900000,
			  "chat": {"id": 4242, "type": "private"},
			  "from": {"id": 4242, "is_bot": false, "first_name": "Ravi"},
			  "text": "tea 20"}}""";

	@Autowired MockMvc mvc;
	@Autowired InboundMessageRepository messages;

	@Test
	void acceptsUpdatesWithTheSecretOnly() throws Exception {
		mvc.perform(post("/api/webhooks/telegram").contentType(MediaType.APPLICATION_JSON).content(UPDATE))
			.andExpect(status().isUnauthorized());
		mvc.perform(post("/api/webhooks/telegram").contentType(MediaType.APPLICATION_JSON).content(UPDATE)
			.header(TelegramWebhookController.SECRET_HEADER, "wrong"))
			.andExpect(status().isUnauthorized());
		assertThat(messages.existsByChannelAndExternalMessageId(ChannelType.TELEGRAM, "900001")).isFalse();

		mvc.perform(post("/api/webhooks/telegram").contentType(MediaType.APPLICATION_JSON).content(UPDATE)
			.header(TelegramWebhookController.SECRET_HEADER, "s3cret"))
			.andExpect(status().isOk());
		assertThat(messages.existsByChannelAndExternalMessageId(ChannelType.TELEGRAM, "900001")).isTrue();

		// Telegram retries deliveries; a repeat is accepted but not stored twice.
		mvc.perform(post("/api/webhooks/telegram").contentType(MediaType.APPLICATION_JSON).content(UPDATE)
			.header(TelegramWebhookController.SECRET_HEADER, "s3cret"))
			.andExpect(status().isOk());
	}
}
