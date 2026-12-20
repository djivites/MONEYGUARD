package com.moneyguard.agents;

import java.time.LocalDate;

import com.moneyguard.transactions.PaymentMode;

/**
 * A question about spending as a plan the database can run. It holds no results.
 *
 * @param compareFrom only for {@link Kind#COMPARE}, as is {@code compareTo}
 * @param category    an existing category name, or null for all
 * @param merchant    a shop or item such as "Swiggy" or "biryani", or null for all
 * @param limit       how many rows to show for lists
 */
public record SpendingQuestion(Kind kind, LocalDate from, LocalDate to, LocalDate compareFrom, LocalDate compareTo,
		String category, String merchant, PaymentMode paymentMode, int limit) {

	/** Stands for "since the beginning". */
	public static final LocalDate EVER = LocalDate.of(2000, 1, 1);

	public enum Kind {
		TOTAL, BY_CATEGORY, TOP_SHOPS, BIGGEST, LIST, COMPARE, DAILY_AVERAGE, OTHER
	}
}
