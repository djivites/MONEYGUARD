package com.moneyguard.ai;

import java.util.List;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Replaces personal identifiers with placeholders before text leaves for an LLM
 * (PRD section 12). Amounts stay intact: only long digit runs and identifier shapes match.
 */
@Component
public class PiiMasker {

	private record Rule(Pattern pattern, Function<MatchResult, String> replacement) {

		Rule(Pattern pattern, String fixed) {
			this(pattern, match -> fixed);
		}
	}

	// Order matters: emails before UPI ids, card numbers before Aadhaar, phones before accounts.
	private static final List<Rule> RULES = List.of(
			new Rule(Pattern.compile("\\b[\\w.+-]+@[\\w-]+\\.[\\w.]{2,}\\b"), "[email]"),
			new Rule(Pattern.compile("\\b[\\w.-]{2,}@[a-zA-Z]{2,}\\b"), "[upi-id]"),
			new Rule(Pattern.compile("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b"), "[pan]"),
			// 13-19 digits: a card if it passes the Luhn checksum, otherwise a bank account.
			new Rule(Pattern.compile("\\b\\d(?:[ -]?\\d){12,18}\\b"),
					match -> passesLuhn(match.group().replaceAll("\\D", "")) ? "[card]" : "[account]"),
			new Rule(Pattern.compile("\\b\\d{4}[ -]?\\d{4}[ -]?\\d{4}\\b"), "[aadhaar]"),
			new Rule(Pattern.compile("(?:\\+91[ -]?|\\b0)?\\b[6-9]\\d{4}[ -]?\\d{5}\\b"), "[phone]"),
			new Rule(Pattern.compile("\\b\\d{9,18}\\b"), "[account]"));

	public String mask(String text) {
		if (text == null || text.isEmpty()) {
			return text;
		}
		String masked = text;
		for (Rule rule : RULES) {
			masked = rule.pattern().matcher(masked).replaceAll(match -> rule.replacement().apply(match));
		}
		return masked;
	}

	static boolean passesLuhn(String digits) {
		int sum = 0;
		boolean doubleIt = false;
		for (int i = digits.length() - 1; i >= 0; i--) {
			int d = digits.charAt(i) - '0';
			if (doubleIt) {
				d *= 2;
				if (d > 9) {
					d -= 9;
				}
			}
			sum += d;
			doubleIt = !doubleIt;
		}
		return sum % 10 == 0;
	}
}
