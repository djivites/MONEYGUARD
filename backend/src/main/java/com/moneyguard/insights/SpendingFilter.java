package com.moneyguard.insights;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.moneyguard.transactions.PaymentMode;

/**
 * Which expenses to count; always one user's. Passed to the queries as parameters, never as SQL.
 *
 * @param categoryIds empty for every category
 * @param merchant    part of the shop name, or null
 */
public record SpendingFilter(UUID userId, LocalDate from, LocalDate to, Collection<Long> categoryIds, String merchant,
		PaymentMode paymentMode) {

	public static SpendingFilter everything(UUID userId, LocalDate from, LocalDate to) {
		return new SpendingFilter(userId, from, to, List.of(), null, null);
	}

	public SpendingFilter during(LocalDate newFrom, LocalDate newTo) {
		return new SpendingFilter(userId, newFrom, newTo, categoryIds, merchant, paymentMode);
	}

	public boolean anyCategory() {
		return categoryIds.isEmpty();
	}

	public Collection<Long> ids() {
		return categoryIds.isEmpty() ? List.of(-1L) : categoryIds; // SQL does not allow an empty list
	}

	public boolean anyMode() {
		return paymentMode == null;
	}

	public PaymentMode mode() {
		return paymentMode == null ? PaymentMode.OTHER : paymentMode;
	}

	/**
	 * Matches whole words from their start, so "domino" finds "Domino's Pizza". Short words must match
	 * completely, so "tea" does not find "Team lunch".
	 */
	public String merchantPattern() {
		if (merchant == null) {
			return "%";
		}
		String m = merchant.trim().toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_");
		return "% " + m + (m.length() < 4 ? " %" : "%");
	}
}
