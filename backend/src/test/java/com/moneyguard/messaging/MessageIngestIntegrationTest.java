package com.moneyguard.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.ExtractionAgent;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.users.ChatLinkRepository;

@IntegrationTest
class MessageIngestIntegrationTest {

	@Autowired MessageIngestService ingest;
	@Autowired InboundMessageRepository messages;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;
	@Autowired RecordingChannel channel;
	@Autowired FakeLlm llm;

	@BeforeEach
	void clear() {
		channel.clear();
		llm.reset();
		llm.answer(ExtractionAgent.LlmResult.class, new ExtractionAgent.LlmResult(List.of()));
	}

	@Test
	void firstMessageCreatesAnAccountAndSendsTheWelcome() {
		String chat = Messages.newChatId();

		assertThat(ingest.ingest(Messages.text(chat, "hello"))).isEqualTo(MessageIngestService.Result.ACCEPTED);

		var link = links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow();
		assertThat(link.getChatId()).isEqualTo(chat);
		assertThat(link.getUser().getName()).isEqualTo("Asha");
		assertThat(link.getUser().getConsentAt()).isNotNull();
		assertThat(channel.sent.getFirst().text()).contains("MoneyGuard", "Privacy", "delete my data");
		assertThat(channel.sent).allMatch(s -> s.recipientId().equals(chat));
	}

	@Test
	void welcomeIsSentOnlyOnce() {
		String chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "hello"));
		channel.clear();

		ingest.ingest(Messages.text(chat, "spent 250 on lunch"));

		assertThat(channel.sent).noneMatch(s -> s.text().contains("Privacy"));
	}

	@Test
	void sameMessageIsHandledOnlyOnce() {
		String chat = Messages.newChatId();
		IncomingMessage message = Messages.text(chat, "upd-" + chat, "auto 80");

		assertThat(ingest.ingest(message)).isEqualTo(MessageIngestService.Result.ACCEPTED);
		int repliesAfterFirst = channel.sent.size();
		assertThat(ingest.ingest(message)).isEqualTo(MessageIngestService.Result.DUPLICATE);

		assertThat(channel.sent).hasSize(repliesAfterFirst);
	}

	@Test
	void processedMessagesKeepNoContent() {
		String chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "upd-" + chat, "tea 20"));

		InboundMessage stored = messages.findByChannelAndExternalMessageId(ChannelType.TELEGRAM, "upd-" + chat)
			.orElseThrow();
		assertThat(stored.getStatus()).isEqualTo(MessageStatus.PROCESSED);
		assertThat(stored.getPayload()).isNull();
		assertThat(stored.getAttempts()).isEqualTo(1);
	}
}
