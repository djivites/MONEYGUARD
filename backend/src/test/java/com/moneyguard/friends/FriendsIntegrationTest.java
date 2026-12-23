package com.moneyguard.friends;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.ExtractionAgent.LlmResult;
import com.moneyguard.agents.ExtractionAgent.LlmResult.Item;
import com.moneyguard.agents.RouterAgent;
import com.moneyguard.agents.SplitAgent.LlmSplit;
import com.moneyguard.auth.SessionCookie;
import com.moneyguard.auth.SessionTokens;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.transactions.Transaction;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.ChatLinkRepository;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

import jakarta.servlet.http.Cookie;

/** Sharing costs with friends, in the chat and on the dashboard. Only the user's share is spending. */
@IntegrationTest
@AutoConfigureMockMvc
class FriendsIntegrationTest {

	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired FakeLlm llm;
	@Autowired TransactionRepository transactions;
	@Autowired FriendLedger ledger;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;
	@Autowired UserRepository users;
	@Autowired MockMvc mvc;
	@Autowired SessionTokens tokens;

	private String chat;

	@BeforeEach
	void setUp() {
		llm.reset();
		chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "hi"));
		channel.clear();
	}

	@Test
	void whenTheUserPaysOnlyTheirShareIsSpendingAndFriendsOweTheRest() {
		splitLunch();

		RecordingChannel.Sent reply = channel.last();
		assertThat(reply.text()).isEqualTo("""
				✅ Saved your share ₹300 · Lunch · Eating out · UPI
				🤝 You paid ₹1,200. Rahul, Priya and Sam owe you ₹300 each.
				🆕 New: Rahul, Priya and Sam. If that's a typo, tap Undo.""");
		assertThat(reply.buttonTitles()).containsExactly("↩️ Undo", "✏️ Category");

		Transaction saved = onlyExpense();
		assertThat(saved.getAmount()).isEqualByComparingTo("300");
		assertThat(saved.getNote()).isEqualTo("Split ₹1,200 with Rahul, Priya and Sam");
		assertThat(balances()).containsExactly("Rahul=300.00", "Priya=300.00", "Sam=300.00");

		answer(new LlmSplit("BALANCE", null, null, null, null, null, null, null, null, null, null, null, null, 0.9));
		ingest.ingest(Messages.text(chat, "who owes me?"));
		assertThat(channel.last().text()).isEqualTo("""
				🤝 Friends:
				• Rahul owes you ₹300
				• Priya owes you ₹300
				• Sam owes you ₹300
				Altogether you are owed ₹900.""");
	}

	@Test
	void undoingTheExpenseAlsoForgetsWhatFriendsOweForIt() {
		splitLunch();

		ingest.ingest(Messages.tap(chat, channel.last().buttonIds().getFirst(), channel.last().ref()));

		assertThat(transactions.countByUser_Id(userId())).isZero();
		assertThat(balances()).containsOnly("Rahul=0", "Priya=0", "Sam=0");
	}

	@Test
	void aFriendPayingForTheUserIsTheirSpendingAndADebtThatCanBePaidBack() {
		answer(new LlmSplit("SHARED", 80.0, "auto", null, null, "Transport", "Rahul", List.of(), List.of(), true, null, null, null,
				0.95));
		ingest.ingest(Messages.text(chat, "Rahul paid auto 80 for me"));

		assertThat(channel.last().text()).startsWith("✅ Saved ₹80 · Auto · Cab and auto, paid by Rahul\n🤝 You owe Rahul ₹80.");
		Transaction saved = onlyExpense();
		assertThat(saved.getPaymentMode()).isNull();
		assertThat(saved.getNote()).isEqualTo("Paid by Rahul");

		// "Rahul" is now a friend, so this is not a payment to a shop called Rahul.
		answer(new LlmSplit("SETTLE", 80.0, null, null, null, null, "me", null, null, null, null, null, "Rahul", 0.95));
		ingest.ingest(Messages.text(chat, "paid Rahul 80"));

		assertThat(channel.last().text()).isEqualTo("🤝 Noted: You paid Rahul ₹80. You and Rahul are even.");
		assertThat(transactions.countByUser_Id(userId())).as("paying back is not spending").isEqualTo(1);

		ingest.ingest(Messages.tap(chat, channel.last().buttonIds().getFirst(), channel.last().ref()));
		assertThat(balances()).containsExactly("Rahul=-80.00");
	}

	@Test
	void payingForAFriendAloneIsNotTheUsersSpending() {
		answer(new LlmSplit("SHARED", 500.0, "movie ticket", null, null, null, "me", List.of("Sam"), List.of(),
				false, null, null, null, 0.95));
		ingest.ingest(Messages.text(chat, "I paid 500 for Sam's movie ticket, he owes me"));

		assertThat(channel.last().text())
			.startsWith("🤝 Sam owes you ₹500 for Movie ticket. Not counted as your spending.");
		assertThat(transactions.countByUser_Id(userId())).isZero();
		assertThat(balances()).containsExactly("Sam=500.00");
	}

	@Test
	void aDoubtfulSplitSavesNothing() {
		answer(new LlmSplit("SHARED", 1200.0, "lunch", null, null, null, "me", List.of("Rahul"), List.of(), true,
				null, null, null, 0.5));
		ingest.ingest(Messages.text(chat, "lunch 1200 split with Rahul"));

		assertThat(channel.last().text()).startsWith("🤔 I'm not sure");
		assertThat(transactions.countByUser_Id(userId())).isZero();
		assertThat(balances()).isEmpty();
	}

	@Test
	void aShortReplyToAnUnsureAnswerIsReadWithTheMessageItAnswers() {
		splitLunch(); // Rahul and Priya are known friends, as in a real chat
		// The router reads "i paid" alone as nothing in particular; the waiting message makes it about friends.
		llm.answer(RouterAgent.LlmDecision.class, new RouterAgent.LlmDecision("OTHER", 0.9));
		llm.answer(LlmSplit.class, (java.util.function.Function<String, LlmSplit>) text -> {
			if (text.contains("dinner") && text.contains("i paid")) {
				return new LlmSplit("SHARED", 900.0, "dinner", null, null, null, "me", List.of("Rahul", "Priya"),
						List.of(new LlmSplit.Part("Rahul", 400.0)), true, 200.0, null, null, 0.95);
			}
			if (text.contains("dinner")) {
				return new LlmSplit("SHARED", 900.0, "dinner", null, null, null, null, List.of("Rahul", "Priya"),
						List.of(), true, 200.0, null, null, 0.5);
			}
			return new LlmSplit("SHARED", null, null, null, null, null, "me", List.of(), List.of(), true, null, null,
					null, 0.9);
		});

		ingest.ingest(Messages.text(chat, "dinner 900, my part 200, Rahul 400, Priya the rest"));
		assertThat(channel.last().text()).startsWith("🤔 I'm not sure").contains("I paid");
		assertThat(balances()).containsExactly("Rahul=300.00", "Priya=300.00", "Sam=300.00");

		ingest.ingest(Messages.text(chat, "i paid"));

		assertThat(channel.last().text()).startsWith("✅ Saved your share ₹200 · Dinner");
		assertThat(balances()).containsExactly("Rahul=700.00", "Priya=600.00", "Sam=300.00");
	}

	@Test
	void whenItIsUnclearHowAFriendWasPartOfItTheBotAsksAndJustMineIsAnOrdinaryExpense() {
		splitLunch();
		answer(new LlmSplit("OTHER", 300.0, "dinner", null, null, null, null, null, null, null, null, null, null, 0.9));
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(300.0, null, "dinner", null, null, null, 0.95))));

		ingest.ingest(Messages.text(chat, "dinner with Rahul 300"));

		RecordingChannel.Sent question = channel.last();
		assertThat(question.text()).isEqualTo("🤔 How was Rahul part of this? Nothing is saved yet.");
		assertThat(question.buttonTitles())
			.containsExactly("👤 Just mine", "🤝 I paid, we shared", "🎁 I paid for Rahul", "🙋 Rahul paid for me",
					"💸 I paid Rahul back");
		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);

		ingest.ingest(Messages.tap(chat, question.buttonIds().getFirst(), question.ref()));

		assertThat(channel.last().text()).startsWith("✅ Saved ₹300 · Dinner");
		assertThat(transactions.countByUser_Id(userId())).isEqualTo(2);
		assertThat(balances()).containsExactly("Rahul=300.00", "Priya=300.00", "Sam=300.00");
	}

	@Test
	void anExpenseThatMentionsSomeoneNewAsksFirst() {
		llm.answer(LlmResult.class,
				new LlmResult(List.of(new Item(400.0, null, "lunch", null, null, null, 0.95)), "roommate"));

		ingest.ingest(Messages.text(chat, "lunch with my roommate 400"));

		RecordingChannel.Sent question = channel.last();
		assertThat(question.text()).isEqualTo("🤔 How was Roommate part of this? Nothing is saved yet.");
		assertThat(question.buttonTitles()).contains("🎁 I paid for Roommate");
		assertThat(transactions.countByUser_Id(userId())).isZero();

		ingest.ingest(Messages.tap(chat, question.buttonIds().getFirst(), question.ref()));

		assertThat(channel.last().text()).startsWith("✅ Saved ₹400 · Lunch");
		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);
	}

	@Test
	void aBillThatOnlySaysWhoWasThereAsksBeforeSplitting() {
		splitLunch();
		llm.answer(LlmSplit.class, (java.util.function.Function<String, LlmSplit>) text ->
				new LlmSplit("SHARED", 120.0, "coffee", null, null, null, "me", List.of("Rahul"), List.of(), true, null,
						null, null, 0.95));

		ingest.ingest(Messages.text(chat, "coffee with Rahul 120"));

		RecordingChannel.Sent question = channel.last();
		assertThat(question.text()).isEqualTo("🤔 How was Rahul part of this? Nothing is saved yet.");
		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);

		ingest.ingest(Messages.tap(chat, "k:s", question.ref()));

		assertThat(channel.last().text()).startsWith("✅ Saved your share ₹60 · Coffee");
		assertThat(balances()).first().isEqualTo("Rahul=360.00");
	}

	@Test
	void someoneNewFromTheExpenseReaderIsKeptForTheTap() {
		llm.answer(LlmResult.class,
				new LlmResult(List.of(new Item(500.0, null, "medicine", null, null, null, 0.95)), "mom"));
		// After the tap the model names nobody, as the real one did; the name comes from the question.
		answer(new LlmSplit("OTHER", 500.0, "medicine", null, null, null, null, List.of(), List.of(), null, null, null,
				null, 0.6));

		ingest.ingest(Messages.text(chat, "paid 500 for mom's medicine"));
		RecordingChannel.Sent question = channel.last();
		assertThat(question.text()).isEqualTo("🤔 How was Mom part of this? Nothing is saved yet.");

		ingest.ingest(Messages.tap(chat, "k:o", question.ref()));

		assertThat(channel.last().text()).startsWith("🤝 Mom owes you ₹500 for Medicine. Not counted as your spending.");
		assertThat(balances()).containsExactly("Mom=500.00");
		assertThat(transactions.countByUser_Id(userId())).isZero();
	}

	@Test
	void anExpenseWithNobodyElseIsSavedAtOnce() {
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(250.0, null, "lunch", null, null, null, 0.95))));

		ingest.ingest(Messages.text(chat, "lunch 250"));

		assertThat(channel.last().text()).startsWith("✅ Saved ₹250 · Lunch");
	}

	@Test
	void theAnswerToTheQuestionIsReadWithTheMessage() {
		splitLunch();
		// The model never works it out; the tap decides that this was paying Rahul back.
		answer(new LlmSplit("OTHER", 100.0, "cab", null, null, null, null, null, null, null, null, null, null, 0.6));

		ingest.ingest(Messages.text(chat, "gave 100 to rahul for cab"));
		RecordingChannel.Sent question = channel.last();
		ingest.ingest(Messages.tap(chat, question.buttonIds().getLast(), question.ref()));

		assertThat(channel.last().text()).startsWith("🤝 Noted: You paid Rahul ₹100");
		assertThat(llm.calls.getLast().user()).isEqualTo("gave 100 to rahul for cab");
		assertThat(balances()).first().isEqualTo("Rahul=400.00");
	}

	@Test
	void theDashboardShowsBalancesAndRecordsPaymentsBack() throws Exception {
		splitLunch();
		User me = users.findById(userId()).orElseThrow();
		long rahul = ledger.find(me.getId(), "rahul").orElseThrow().getId();

		as(me, get("/api/friends")).andExpect(status().isOk())
			.andExpect(jsonPath("$[0].name").value("Rahul"))
			.andExpect(jsonPath("$[0].balance").value(300.0))
			.andExpect(jsonPath("$[0].recent[0].what").value("Lunch"));

		pay(me, rahul, "500").andExpect(status().isBadRequest());
		pay(me, rahul, "100").andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(200.0));
		pay(me, rahul, "200").andExpect(status().isOk()).andExpect(jsonPath("$.balance").value(0.0));
		pay(me, rahul, "1").andExpect(status().isConflict());

		User stranger = users.save(new User());
		pay(stranger, rahul, "1").andExpect(status().isNotFound());
		as(stranger, get("/api/friends")).andExpect(jsonPath("$").isEmpty());
	}

	private void splitLunch() {
		answer(new LlmSplit("SHARED", 1200.0, "lunch", null, "UPI", "Eating out", "me",
				List.of("Rahul", "Priya", "Sam"), List.of(), true, null, null,
				null, 0.95));
		ingest.ingest(Messages.text(chat, "lunch 1200 split with Rahul, Priya and Sam, I paid upi"));
	}

	private void answer(LlmSplit split) {
		llm.answer(LlmSplit.class, split);
	}

	private Transaction onlyExpense() {
		List<Transaction> all = transactions.findAll().stream()
			.filter(t -> t.getUser().getId().equals(userId()))
			.toList();
		assertThat(all).hasSize(1);
		return all.getFirst();
	}

	private List<String> balances() {
		return ledger.balances(userId()).stream()
			.map(b -> b.name() + "=" + (b.amount().signum() == 0 ? "0" : b.amount().setScale(2).toPlainString()))
			.toList();
	}

	private UUID userId() {
		return links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow()
			.getUser().getId();
	}

	private ResultActions pay(User user, long friend, String amount) throws Exception {
		return as(user, post("/api/friends/" + friend + "/payments").contentType(MediaType.APPLICATION_JSON)
			.content("{\"amount\":" + new BigDecimal(amount) + "}"));
	}

	private ResultActions as(User user, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
		return mvc.perform(request.cookie(new Cookie(SessionCookie.NAME, tokens.create(user.getId()))));
	}
}
