package com.moneyguard.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Writes amounts the Indian way: ₹1,50,000. */
public final class Money {

	public static final String RUPEES = "INR";

	private Money() {
	}

	public static String format(BigDecimal amount, String currency) {
		BigDecimal value = amount.setScale(2, RoundingMode.HALF_UP);
		boolean wholeRupees = value.stripTrailingZeros().scale() <= 0;
		String plain = value.abs().toPlainString();
		String rupees = plain.substring(0, plain.indexOf('.'));
		String number = indianGrouping(rupees) + (wholeRupees ? "" : plain.substring(plain.indexOf('.')));
		if (value.signum() < 0) {
			number = "-" + number;
		}
		return currency == null || RUPEES.equals(currency) ? "₹" + number : currency + " " + number;
	}

	/** 1,50,000 style: the last three digits, then groups of two (lakh, crore). */
	private static String indianGrouping(String digits) {
		if (digits.length() <= 3) {
			return digits;
		}
		String head = digits.substring(0, digits.length() - 3);
		String tail = digits.substring(digits.length() - 3);
		StringBuilder grouped = new StringBuilder();
		int first = head.length() % 2 == 0 ? 2 : 1;
		grouped.append(head, 0, first);
		for (int i = first; i < head.length(); i += 2) {
			grouped.append(',').append(head, i, i + 2);
		}
		return grouped.append(',').append(tail).toString();
	}
}
