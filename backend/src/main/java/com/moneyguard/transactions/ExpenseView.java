package com.moneyguard.transactions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** A saved expense as shown to the user; safe to use outside a database session. */
public record ExpenseView(
		UUID id,
		BigDecimal amount,
		String currency,
		String merchant,
		String category,
		LocalDate date,
		PaymentMode paymentMode) {

	static ExpenseView of(Transaction t) {
		return new ExpenseView(t.getId(), t.getAmount(), t.getCurrency(), t.getMerchant(),
				t.getCategory() == null ? null : t.getCategory().getName(), t.getTxnDate(), t.getPaymentMode());
	}
}
