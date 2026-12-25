package com.moneyguard.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.moneyguard.transactions.PaymentMode;

class RepliesTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);

	@Test
	void theWelcomeWarnsAboutPhotosAndLinksThePrivacyPage() {
		String welcome = Replies.welcome("Asha", "https://moneyguard.onrender.com/");
		assertThat(welcome).startsWith("Hi Asha!")
			.contains("Google may use them to improve its products")
			.endsWith("Details: https://moneyguard.onrender.com/privacy");
	}

	@Test
	void moneyUsesIndianGroupingAndOnlyNeededDecimals() {
		assertThat(Replies.money(new BigDecimal("250.00"), "INR")).isEqualTo("₹250");
		assertThat(Replies.money(new BigDecimal("349.50"), "INR")).isEqualTo("₹349.50");
		assertThat(Replies.money(new BigDecimal("150000"), "INR")).isEqualTo("₹1,50,000");
		assertThat(Replies.money(new BigDecimal("12"), "USD")).isEqualTo("USD 12");
		assertThat(Replies.money(new BigDecimal("12500000.5"), "INR")).isEqualTo("₹1,25,00,000.50");
		assertThat(Replies.money(new BigDecimal("1000"), "INR")).isEqualTo("₹1,000");
	}

	@Test
	void lineShowsOnlyWhatDiffersFromTheUsualCase() {
		assertThat(Replies.line(new BigDecimal("80"), "INR", "auto", null, TODAY, PaymentMode.OTHER, TODAY))
			.isEqualTo("₹80 · Auto");
		assertThat(Replies.line(new BigDecimal("80"), "INR", "auto", "Cab and auto", TODAY, null, TODAY))
			.isEqualTo("₹80 · Auto · Cab and auto");
		assertThat(Replies.line(new BigDecimal("80"), "INR", "auto", null, TODAY.minusDays(1), PaymentMode.CASH, TODAY))
			.isEqualTo("₹80 · Auto · CASH · yesterday");
		assertThat(Replies.line(new BigDecimal("80"), "INR", null, null, LocalDate.of(2026, 12, 1), null, TODAY))
			.isEqualTo("₹80 · Expense · 1 Dec");
	}

	@Test
	void buttonIdsRoundTrip() {
		var parsed = ButtonIds.parse(ButtonIds.of(ButtonIds.SET_CATEGORY, ButtonIds.draft("abc123"), 42));
		assertThat(parsed).isEqualTo(new ButtonIds.Parsed("t", 'd', "abc123", 42L));
		assertThat(ButtonIds.parse("garbage")).isNull();
		assertThat(ButtonIds.parse("t:dabc:notanumber")).isNull();
	}
}
