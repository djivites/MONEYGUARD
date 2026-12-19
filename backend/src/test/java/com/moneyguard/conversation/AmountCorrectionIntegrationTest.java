package com.moneyguard.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.ExtractionAgent.LlmResult;
import com.moneyguard.agents.ExtractionAgent.LlmResult.Item;
import com.moneyguard.agents.RouterAgent.LlmDecision;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.testsupport.FakeSpeech;
import com.moneyguard.testsupport.InMemoryPendingExpenseStore;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.transactions.Transaction;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.ChatLinkRepository;

/** A misheard amount is fixed with "✏️ Amount" and a bare number, then confirmed again. */
@IntegrationTest
class AmountCorrectionIntegrationTest {

	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired FakeLlm llm;
	@Autowired FakeSpeech speech;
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
		ingest.ingest(Messages.text(chat, "hi"));
		channel.clear();
	}

	@Test
	void tapAmountSendTheRightOneAndSave() {
		RecordingChannel.Sent ask = misheardLunch();

		tap(ask, "✏️ Amount");
		var waiting = channel.edited.getLast();
		assertThat(waiting.text()).startsWith("Save ₹15 · Lunch").endsWith("?\n" + Replies.SEND_AMOUNT);
		assertThat(waiting.buttons()).hasSize(2);

		ingest.ingest(Messages.text(chat, "50"));
		assertThat(channel.edited.getLast().text()).isEqualTo("✏️ Lunch: ₹15 → ₹50");
		assertThat(channel.edited.getLast().buttons()).isEmpty();
		RecordingChannel.Sent again = channel.last();
		assertThat(again.text()).startsWith("Save ₹50 · Lunch");
		assertThat(savedAmounts()).isEmpty();

		tap(again, "✅ Save");
		assertThat(savedAmounts()).containsExactly(new BigDecimal("50.00"));
	}

	@Test
	void theAmountCanBeSpokenAlsoInWords() {
		RecordingChannel.Sent ask = misheardLunch();
		tap(ask, "✏️ Amount");
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(50.0, null, null, null, null, null, 0.9))));
		llm.answer(LlmDecision.class,
				new LlmDecision("EXPENSE", 0.9));

		say("Fifty rupees.");

		assertThat(channel.last().text()).startsWith("🎤 “Fifty rupees”\nSave ₹50 · Lunch");
	}

	@Test
	void otherMessagesWorkAsUsualWhileWaiting() {
		RecordingChannel.Sent ask = misheardLunch();
		tap(ask, "✏️ Amount");
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(80.0, null, "auto", null, null, null, 0.95))));

		ingest.ingest(Messages.text(chat, "auto 80"));
		assertThat(channel.last().text()).startsWith("✅ Saved ₹80 · Auto");

		ingest.ingest(Messages.text(chat, "₹50"));
		assertThat(channel.last().text()).startsWith("Save ₹50 · Lunch");
	}

	@Test
	void aNumberAfterCancelIsNotACorrection() {
		RecordingChannel.Sent ask = misheardLunch();
		tap(ask, "✏️ Amount");
		tap(ask, "❌ Cancel");
		llm.answer(LlmResult.class, new LlmResult(List.of()));

		ingest.ingest(Messages.text(chat, "50"));

		assertThat(channel.last().text()).isEqualTo(Replies.NOT_UNDERSTOOD);
		assertThat(savedAmounts()).isEmpty();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "50 | 50", "₹1,250.50 | 1250.50", "Rs. 50 | 50", "50 rupees. | 50",
			"no, it was 50 | 50", "50 not 15 | 50", "नहीं, 50 रुपये | 50", "50/- | 50" })
	void readsABareAmount(String text, String amount) {
		assertThat(AmountCorrection.parse(text)).hasValueSatisfying(a -> assertThat(a).isEqualByComparingTo(amount));
	}

	@ParameterizedTest
	@ValueSource(strings = { "lunch 50", "50 60", "0", "15 nahi 50", "999999999", "fifty", "undo", "" })
	void leavesEverythingElseAlone(String text) {
		assertThat(AmountCorrection.parse(text)).isEmpty();
	}

	private RecordingChannel.Sent misheardLunch() {
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(15.0, null, "lunch", null, null, null, 0.95))));
		say("lunch 15");
		return channel.last();
	}

	private void say(String words) {
		speech.hears = words;
		ingest.ingest(Messages.voice(chat, 3));
	}

	private void tap(RecordingChannel.Sent message, String title) {
		ingest.ingest(Messages.tap(chat, message.buttonIds().get(message.buttonTitles().indexOf(title)), message.ref()));
	}

	private List<BigDecimal> savedAmounts() {
		var user = links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow()
			.getUser().getId();
		return transactions.findAll().stream().filter(t -> t.getUser().getId().equals(user))
			.map(Transaction::getAmount).toList();
	}
}
