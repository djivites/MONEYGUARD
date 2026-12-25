package com.moneyguard.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.IntegrationTest;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.users.ChatLinkRepository;

/** One person's messages for the AI stop at the daily allowance; commands still work. */
@IntegrationTest
class DailyAllowanceIntegrationTest {

	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired FakeLlm llm;
	@Autowired DailyAllowance allowance;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;

	private String chat;

	@BeforeEach
	void setUp() {
		llm.reset();
		chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "/help"));
		channel.clear();
	}

	@Test
	void aMessageAfterTheAllowanceIsUsedUpIsNotReadByTheAi() {
		UUID user = links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow()
			.getUser().getId();
		LocalDate today = LocalDate.now(ConversationService.DEFAULT_ZONE);
		while (allowance.tryUse(user, today)) {
			// use up today's allowance
		}

		ingest.ingest(Messages.text(chat, "spent 250 on lunch"));
		assertThat(channel.last().text()).isEqualTo(Replies.dailyAllowanceUsed(allowance.perDay()));
		assertThat(llm.calls).isEmpty();

		ingest.ingest(Messages.text(chat, "/help"));
		assertThat(channel.last().text()).isEqualTo(Replies.HELP);
	}
}
