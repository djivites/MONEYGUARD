package com.moneyguard.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.ExtractionAgent.LlmResult;
import com.moneyguard.agents.ExtractionAgent.LlmResult.Item;
import com.moneyguard.agents.RouterAgent;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.testsupport.InMemoryPendingExpenseStore;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.ChatLinkRepository;

/** End to end through the pipeline, with a fake LLM: message in, reply and saved data out. */
@IntegrationTest
class ExpenseLoggingIntegrationTest {

	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired FakeLlm llm;
	@Autowired InMemoryPendingExpenseStore drafts;
	@Autowired TransactionRepository transactions;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;

	private String chat;

	@BeforeEach
	void setUp() {
		llm.reset();
		drafts.drafts.clear();
		chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "hi")); // first contact: welcome
		channel.clear();
	}

	@Test
	void confidentExpenseIsSavedWithUndoAndCategoryButtons() {
		extractionReturns(new Item(250.0, "INR", "lunch", null, "UPI", "Eating out", 0.95));

		ingest.ingest(Messages.text(chat, "spent 250 on lunch upi"));

		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);
		RecordingChannel.Sent reply = channel.last();
		assertThat(reply.text()).isEqualTo("✅ Saved ₹250 · Lunch · Eating out · UPI");
		assertThat(reply.buttonTitles()).containsExactly("↩️ Undo", "✏️ Category");
		assertThat(reply.buttonIds()).allMatch(id -> id.length() <= 64);
	}

	@Test
	void severalExpensesInOneMessageAreSavedSeparately() {
		extractionReturns(new Item(80.0, null, "auto", null, null, null, 0.95),
				new Item(20.0, null, "tea", null, null, null, 0.95));

		ingest.ingest(Messages.text(chat, "auto 80, tea 20"));

		assertThat(transactions.countByUser_Id(userId())).isEqualTo(2);
		assertThat(channel.sent).extracting(RecordingChannel.Sent::text)
			.containsExactly("✅ Saved ₹80 · Auto · Cab and auto", "✅ Saved ₹20 · Tea · Tea and snacks");
	}

	@Test
	void doubtfulExpenseIsHeldAndTheUserIsAskedOnce() {
		extractionReturns(new Item(250.0, null, "cafe", null, null, "Eating out", 0.55));

		ingest.ingest(Messages.text(chat, "250 cafe maybe"));

		assertThat(transactions.countByUser_Id(userId())).isZero();
		assertThat(drafts.drafts).hasSize(1);
		RecordingChannel.Sent ask = channel.last();
		assertThat(ask.text()).isEqualTo("Save ₹250 · Cafe · Eating out?");
		assertThat(ask.buttonTitles()).containsExactly("✅ Save", "❌ Cancel", "✏️ Amount", "✏️ Category");
	}

	@Test
	void missingAmountIsAskedFor() {
		// No number in the text, so the router asks the model.
		llm.answer(RouterAgent.LlmDecision.class, new RouterAgent.LlmDecision("EXPENSE", 0.9));
		extractionReturns(new Item(null, null, "lunch", null, null, null, 0.9));

		ingest.ingest(Messages.text(chat, "had lunch at the cafe"));

		assertThat(channel.last().text()).contains("couldn't find an amount", "lunch");
		assertThat(transactions.countByUser_Id(userId())).isZero();
	}

	@Test
	void questionsAndGreetingsNeedNoAi() {
		ingest.ingest(Messages.text(chat, "how much did I spend on food?"));
		ingest.ingest(Messages.text(chat, "thanks"));

		assertThat(llm.calls).isEmpty();
		assertThat(channel.sent.get(0).text()).isEqualTo(Replies.QUESTIONS_NOT_YET);
		assertThat(channel.sent.get(1).text()).isEqualTo(Replies.HELP);
	}

	private void extractionReturns(Item... items) {
		llm.answer(LlmResult.class, new LlmResult(List.of(items)));
	}

	private UUID userId() {
		return links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow()
			.getUser().getId();
	}
}
