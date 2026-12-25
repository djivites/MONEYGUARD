package com.moneyguard.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.moneyguard.IntegrationTest;
import com.moneyguard.ai.AiLimitReached;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;

/** What happens when handling a message fails: keep it for retry, give up after 3 attempts. */
@IntegrationTest
class MessageFailureIntegrationTest {

	@MockitoBean MessageHandler handler;

	@Autowired MessageIngestService ingest;
	@Autowired MessageProcessor processor;
	@Autowired InboundMessageRepository messages;
	@Autowired RecordingChannel channel;

	@Test
	void failedMessageIsKeptForRetryThenAbandonedAfterThreeAttempts() {
		doThrow(new IllegalStateException("LLM timed out")).when(handler).handle(any());
		String chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "fail-" + chat, "spent 250 on lunch"));

		InboundMessage afterFirst = find("fail-" + chat);
		assertThat(afterFirst.getStatus()).isEqualTo(MessageStatus.FAILED);
		assertThat(afterFirst.getPayload()).isNotNull();
		assertThat(afterFirst.getLastError()).contains("LLM timed out");
		assertThat(channel.sent).noneMatch(s -> s.recipientId().equals(chat));

		processor.process(afterFirst.getId());
		processor.process(afterFirst.getId());

		InboundMessage afterThird = find("fail-" + chat);
		assertThat(afterThird.getAttempts()).isEqualTo(MessageProcessor.MAX_ATTEMPTS);
		assertThat(afterThird.getPayload()).isNull();
		assertThat(channel.sent).filteredOn(s -> s.recipientId().equals(chat))
			.extracting(RecordingChannel.Sent::text).containsExactly(MessageProcessor.GAVE_UP_REPLY);
	}

	@Test
	void aUsedUpDailyAllowanceIsAnsweredOnceAndNotRetried() {
		doThrow(new AiLimitReached("Groq")).when(handler).handle(any());
		String chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "limit-" + chat, "spent 250 on lunch"));

		InboundMessage row = find("limit-" + chat);
		assertThat(row.getAttempts()).isEqualTo(1);
		assertThat(row.getPayload()).isNull();
		assertThat(channel.sent).filteredOn(s -> s.recipientId().equals(chat))
			.extracting(RecordingChannel.Sent::text).containsExactly(MessageProcessor.DAILY_LIMIT_REPLY);
	}

	private InboundMessage find(String externalId) {
		return messages.findByChannelAndExternalMessageId(ChannelType.TELEGRAM, externalId).orElseThrow();
	}
}
