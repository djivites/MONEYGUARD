package com.moneyguard.insights;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.IntegrationTest;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.transactions.ExpenseService;
import com.moneyguard.transactions.ExpenseService.NewExpense;
import com.moneyguard.users.ChatLinkRepository;

/** Monday's summary: right numbers, sent once, at a decent hour, and only if wanted. */
@IntegrationTest
class WeeklySummaryIntegrationTest {

	private static final Instant MONDAY_10_AM = Instant.parse("2026-12-21T10:00:00+05:30");

	@Autowired WeeklySummaryJob job;
	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired ExpenseService expenses;
	@Autowired CategoryRepository categories;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;

	private String chat;
	private UUID user;

	@BeforeEach
	void setUp() {
		chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "hi"));
		user = links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow().getUser()
			.getId();
		channel.clear();
	}

	@Test
	void sumsUpLastWeekAndComparesIt() {
		spend("1000", "DMart", "Groceries", "2026-12-14");
		spend("250.50", "Swiggy", "Food delivery", "2026-12-20");
		spend("300", "Uber", "Cab and auto", "2026-12-16");
		spend("400", "DMart", "Groceries", "2026-12-13"); // the week before
		spend("9999", "Today", "Groceries", "2026-12-21"); // this week

		job.run(MONDAY_10_AM);

		assertThat(mine()).singleElement().isEqualTo("""
				📊 Your week, 14–20 Dec
				You spent ₹1,550.50 in 3 expenses, ₹1,150.50 more than the week before.

				• Food: ₹1,250.50
				• Transport: ₹300

				Biggest: 14 Dec · DMart · ₹1,000
				Rose the most: Food, up ₹850.50

				ℹ️ For your information only, not financial advice.
				Send "weekly off" to stop these.""");
	}

	@Test
	void isSentOnceAndCatchesUpUntilWednesdayButNotAtNight() {
		spend("100", "tea", "Tea and snacks", "2026-12-15");

		job.run(Instant.parse("2026-12-21T08:59:00+05:30"));
		job.run(Instant.parse("2026-12-21T21:00:00+05:30"));
		job.run(Instant.parse("2026-12-24T10:00:00+05:30"));
		assertThat(mine()).isEmpty();

		job.run(Instant.parse("2026-12-23T20:30:00+05:30"));
		job.run(Instant.parse("2026-12-23T20:40:00+05:30"));
		assertThat(mine()).hasSize(1);
	}

	@Test
	void nothingIsSentWithoutExpensesOrWhenSwitchedOff() {
		job.run(MONDAY_10_AM);
		assertThat(mine()).isEmpty();

		spend("100", "tea", "Tea and snacks", "2026-12-15");
		ingest.ingest(Messages.text(chat, "weekly off"));
		channel.clear();
		job.run(MONDAY_10_AM);
		assertThat(mine()).isEmpty();

		ingest.ingest(Messages.text(chat, "weekly on"));
		channel.clear();
		job.run(MONDAY_10_AM);
		assertThat(mine()).hasSize(1);
	}

	private List<String> mine() {
		return channel.sent.stream().filter(s -> s.recipientId().equals(chat)).map(RecordingChannel.Sent::text).toList();
	}

	private void spend(String amount, String shop, String category, String date) {
		expenses.record(user, new NewExpense(new BigDecimal(amount), "INR", shop, LocalDate.parse(date), null, 1),
				categories.findByNameIgnoreCase(category).orElseThrow(), null);
	}
}
