package com.moneyguard.agents;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import com.moneyguard.transactions.PaymentMode;

/**
 * One expense found in a message, after validation.
 *
 * @param amount       null when no usable amount was found (the user must be asked)
 * @param merchant     shop or service, or a short description such as "lunch"
 * @param categoryHint the model's category suggestion (a known category name) or null
 * @param confidence   0..1; low values mean "ask the user before saving"
 * @param issues       why confidence was lowered, for the audit log
 */
public record ExtractedExpense(
		BigDecimal amount,
		String currency,
		String merchant,
		LocalDate date,
		PaymentMode paymentMode,
		String categoryHint,
		double confidence,
		List<String> issues) {
}
