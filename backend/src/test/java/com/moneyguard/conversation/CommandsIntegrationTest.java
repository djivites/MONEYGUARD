package com.moneyguard.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.ExtractionAgent.LlmResult;
import com.moneyguard.agents.ExtractionAgent.LlmResult.Item;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.testsupport.InMemoryPendingExpenseStore;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.ChatLinkRepository;

/** Text commands: help, undo, delete my data. */
@IntegrationTest
class CommandsIntegrationTest {

	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired FakeLlm llm;
	@Autowired InMemoryPendingExpenseStore drafts;
	@Autowired TransactionRepository transactions;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;
	@Autowired JdbcTemplate jdbc;

	private String chat;

	@BeforeEach
	void setUp() {
		llm.reset();
		drafts.drafts.clear();
		chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "hi"));
		channel.clear();
	}

	@Test
	void helpListsWhatToSend() {
		ingest.ingest(Messages.text(chat, "/help"));
		assertThat(channel.last().text()).isEqualTo(Replies.HELP);
		assertThat(llm.calls).isEmpty();
	}

	@Test
	void undoRemovesOnlyTheLatestEntry() {
		log("tea", 20.0);
		log("auto", 80.0);

		ingest.ingest(Messages.text(chat, "undo"));
		assertThat(channel.last().text()).isEqualTo("↩️ Removed ₹80 · Auto");
		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);

		ingest.ingest(Messages.text(chat, "undo"));
		ingest.ingest(Messages.text(chat, "undo"));
		assertThat(channel.last().text()).isEqualTo(Replies.NOTHING_TO_UNDO);
	}

	@Test
	void deleteMyDataAsksFirstAndKeepsDataOnNo() {
		log("tea", 20.0);
		ingest.ingest(Messages.text(chat, "delete my data"));
		RecordingChannel.Sent ask = channel.last();
		assertThat(ask.text()).isEqualTo(Replies.CONFIRM_DELETE);

		ingest.ingest(Messages.tap(chat, ButtonIds.DELETE_NO, ask.ref()));

		assertThat(channel.edited.getLast().text()).isEqualTo(Replies.KEPT);
		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);
	}

	@Test
	void deleteMyDataErasesEverythingAboutTheUser() {
		log("tea", 20.0);
		ingest.ingest(Messages.text(chat, "food budget 5000"));
		UUID user = userId();
		ingest.ingest(Messages.text(chat, "delete my data"));
		ingest.ingest(Messages.tap(chat, ButtonIds.DELETE_YES, channel.last().ref()));

		assertThat(channel.edited.getLast().text()).isEqualTo(Replies.DELETED);
		for (String table : List.of("users", "chat_links", "transactions", "messages", "audit_log",
				"user_overrides", "budgets", "insights", "web_chat_messages", "friends", "friend_entries")) {
			String column = table.equals("users") ? "id" : "user_id";
			assertThat(jdbc.queryForObject("select count(*) from " + table + " where " + column + " = ?",
					Long.class, user)).as(table).isZero();
		}

		// Writing again starts a fresh account with the welcome message.
		channel.clear();
		ingest.ingest(Messages.text(chat, "hi"));
		assertThat(channel.sent.getFirst().text()).startsWith("Hi");
		assertThat(userId()).isNotEqualTo(user);
	}

	private void log(String merchant, double amount) {
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(amount, null, merchant, null, null, null, 0.95))));
		ingest.ingest(Messages.text(chat, merchant + " " + (int) amount));
	}

	private UUID userId() {
		return links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow()
			.getUser().getId();
	}
}
