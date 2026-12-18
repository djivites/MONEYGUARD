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
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.testsupport.InMemoryPendingExpenseStore;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.ChatLinkRepository;

/** Tapping the reply buttons: undo, category picker with learning, draft save/cancel. */
@IntegrationTest
class ButtonFlowIntegrationTest {

	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired FakeLlm llm;
	@Autowired InMemoryPendingExpenseStore drafts;
	@Autowired TransactionRepository transactions;
	@Autowired CategoryRepository categories;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;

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
	void undoRemovesTheEntryAndEditsTheMessage() {
		RecordingChannel.Sent saved = logConfident("lunch", 250.0, "Eating out");

		tap(saved, "↩️ Undo");

		assertThat(transactions.countByUser_Id(userId())).isZero();
		assertThat(channel.edited.getLast().text()).isEqualTo("↩️ Removed ₹250 · Lunch");
		assertThat(channel.edited.getLast().buttons()).isEmpty();
		assertThat(channel.acknowledged).hasSize(1);

		tap(saved, "↩️ Undo"); // a second tap on the old message
		assertThat(channel.edited.getLast().text()).contains("already removed");
	}

	@Test
	void changingTheCategoryIsLearnedForThatMerchant() {
		RecordingChannel.Sent saved = logConfident("Swiggy", 300.0, null); // rule says Food delivery
		assertThat(saved.text()).contains("Food delivery");

		tap(saved, "✏️ Category");
		RecordingChannel.Edited parents = channel.edited.getLast();
		assertThat(titles(parents)).contains("Food", "Transport", "Other");

		tapEdited(parents, "Food");
		RecordingChannel.Edited children = channel.edited.getLast();
		assertThat(titles(children)).contains("Groceries", "Food delivery", "Just Food");

		tapEdited(children, "Groceries");
		assertThat(channel.edited.getLast().text()).isEqualTo("✅ Saved ₹300 · Swiggy · Groceries");
		assertThat(transactions.findAll().stream().filter(t -> "Swiggy".equals(t.getMerchant()))
			.map(t -> categories.findById(t.getCategory().getId()).orElseThrow().getName()))
			.contains("Groceries");

		// Next time Swiggy goes straight to Groceries for this user.
		RecordingChannel.Sent next = logConfident("swiggy", 120.0, null);
		assertThat(next.text()).isEqualTo("✅ Saved ₹120 · Swiggy · Groceries");
	}

	@Test
	void draftCanBeSavedOrCancelled() {
		RecordingChannel.Sent ask = logDoubtful("cafe", 250.0);
		tap(ask, "✅ Save");
		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);
		assertThat(channel.edited.getLast().text()).startsWith("✅ Saved ₹250 · Cafe");
		assertThat(drafts.drafts).isEmpty();

		RecordingChannel.Sent second = logDoubtful("dhaba", 90.0);
		tap(second, "❌ Cancel");
		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);
		assertThat(channel.edited.getLast().text()).isEqualTo("❌ Not saved.");
	}

	@Test
	void expiredDraftSaysSo() {
		RecordingChannel.Sent ask = logDoubtful("cafe", 250.0);
		drafts.drafts.clear(); // as if 24 hours passed

		tap(ask, "✅ Save");

		assertThat(channel.edited.getLast().text()).isEqualTo(ButtonActions.EXPIRED);
		assertThat(transactions.countByUser_Id(userId())).isZero();
	}

	@Test
	void someoneElsesButtonDoesNothing() {
		RecordingChannel.Sent saved = logConfident("lunch", 250.0, "Eating out");
		String stranger = Messages.newChatId();
		ingest.ingest(Messages.text(stranger, "hi"));

		String undoId = saved.buttonIds().get(saved.buttonTitles().indexOf("↩️ Undo"));
		ingest.ingest(Messages.tap(stranger, undoId, saved.ref()));

		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);
	}

	private RecordingChannel.Sent logConfident(String merchant, double amount, String hint) {
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(amount, null, merchant, null, null, hint, 0.95))));
		ingest.ingest(Messages.text(chat, merchant + " " + (int) amount));
		return channel.last();
	}

	private RecordingChannel.Sent logDoubtful(String merchant, double amount) {
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(amount, null, merchant, null, null, null, 0.5))));
		ingest.ingest(Messages.text(chat, merchant + " " + (int) amount));
		return channel.last();
	}

	private void tap(RecordingChannel.Sent message, String title) {
		String id = message.buttonIds().get(message.buttonTitles().indexOf(title));
		ingest.ingest(Messages.tap(chat, id, message.ref()));
	}

	private void tapEdited(RecordingChannel.Edited message, String title) {
		String id = message.buttons().stream().flatMap(List::stream)
			.filter(b -> b.title().equals(title)).findFirst().orElseThrow().id();
		ingest.ingest(Messages.tap(chat, id, message.ref()));
	}

	private static List<String> titles(RecordingChannel.Edited message) {
		return message.buttons().stream().flatMap(List::stream).map(b -> b.title()).toList();
	}

	private UUID userId() {
		return links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow()
			.getUser().getId();
	}
}
