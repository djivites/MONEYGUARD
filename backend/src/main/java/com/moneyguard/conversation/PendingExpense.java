package com.moneyguard.conversation;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.UUID;

import com.moneyguard.transactions.PaymentMode;

/**
 * An expense the bot was not sure about, waiting for the user to confirm (FR-5).
 *
 * @param token short random id used in button data
 */
public record PendingExpense(
		String token,
		UUID userId,
		long messageId,
		BigDecimal amount,
		String currency,
		String merchant,
		LocalDate date,
		PaymentMode paymentMode,
		Long categoryId,
		double confidence) {

	private static final String ALPHABET = "abcdefghijkmnopqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
	private static final SecureRandom RANDOM = new SecureRandom();

	public static String newToken() {
		StringBuilder token = new StringBuilder(10);
		for (int i = 0; i < 10; i++) {
			token.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
		}
		return token.toString();
	}

	public PendingExpense withAmount(BigDecimal newAmount) {
		return new PendingExpense(token, userId, messageId, newAmount, currency, merchant, date, paymentMode,
				categoryId, confidence);
	}

	public PendingExpense withCategory(Long newCategoryId) {
		return new PendingExpense(token, userId, messageId, amount, currency, merchant, date, paymentMode,
				newCategoryId, confidence);
	}
}
