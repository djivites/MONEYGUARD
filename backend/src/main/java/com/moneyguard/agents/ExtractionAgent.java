package com.moneyguard.agents;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.moneyguard.ai.LlmProvider;
import com.moneyguard.audit.AuditService;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.transactions.PaymentMode;

/**
 * Turns a text message (later also a transcript or receipt text) into structured expenses
 * (FR-1, FR-2). The LLM only reads; it never adds amounts together. Its output is validated
 * here, and anything doubtful lowers the confidence so the user is asked instead.
 */
@Component
public class ExtractionAgent {

	static final String AGENT = "extraction";

	/** The most anyone logs in one message; larger numbers are probably not amounts. */
	static final BigDecimal MAX_AMOUNT = new BigDecimal("10000000");

	private static final Pattern MULTIPLIER_WORDS = Pattern.compile(
			"(?i)\\d\\s*(k|K)\\b|thousand|hazar|hazaar|lakh|lac|crore|sau|hundred");

	static final String SYSTEM_PROMPT = """
			You extract expenses from one chat message sent to an expense tracker in India. The
			message may be English, Hindi or Hinglish. Today is %s (%s).

			Return every separate expense in the message. Rules:
			- One entry per item; never add amounts together ("auto 80, tea 20" is two entries).
			- amount: a number in rupees. Convert words ("do sau" = 200, "1.5k" = 1500). Null if no amount.
			- currency: "INR" unless another currency is stated.
			- merchant: the shop, app or service ("Swiggy", "Uber"); otherwise a short item ("lunch", "tea").
			  Always in English letters, also when the message is in Hindi script ("दवाई" -> "dawai").
			- date: ISO yyyy-MM-dd. Resolve "today", "yesterday", "kal" (yesterday when in the past).
			  Use today if not stated. Never a future date.
			- paymentMode: one of UPI, CASH, CARD, NETBANKING, WALLET, OTHER, or null if not stated.
			- category: the most specific sub-category that fits, written exactly as listed; use a
			  top-level name only when none of its sub-categories fits, or null. Meals and dishes
			  ("lunch", "biryani") are Eating out unless ordered on a delivery app; small snacks and
			  drinks ("chai", "samosa", "ice cream") are Tea and snacks; monthly plans of a service
			  ("Amazon Prime", "YouTube Premium") are Subscriptions. Categories (top-level: sub-categories):
			%s
			- confidence: 0 to 1, how sure you are of the amount and merchant together.
			If the message contains no expense, return an empty list.

			person: when the message names another person or a relation ("Ankit", "mom", "bhai", "my
			friend", "roommate", "colleague") who was with the user, paid, shared, or was paid for or
			to, that name or relation as written; otherwise null. Not shops, apps, drivers or the user.""";

	/** @param person another person or relation the message mentions, or null */
	public record LlmResult(List<Item> expenses, String person) {

		public LlmResult(List<Item> expenses) {
			this(expenses, null);
		}

		public record Item(Double amount, String currency, String merchant, String date, String paymentMode,
				String category, Double confidence) {
		}
	}

	private final LlmProvider llm;
	private final AuditService audit;
	private final CategoryRepository categories;

	public ExtractionAgent(LlmProvider llm, AuditService audit, CategoryRepository categories) {
		this.llm = llm;
		this.audit = audit;
		this.categories = categories;
	}

	/** What a message says: its expenses, and someone else it mentions (who may have paid or shared). */
	public record Reading(List<ExtractedExpense> expenses, String person) {
	}

	public List<ExtractedExpense> extract(UUID userId, long messageId, String text, ZoneId zone) {
		return read(userId, messageId, text, zone).expenses();
	}

	public Reading read(UUID userId, long messageId, String text, ZoneId zone) {
		LocalDate today = LocalDate.now(zone);
		List<Category> all = categories.findAllByOrderByIdAsc();
		List<String> categoryNames = all.stream().map(Category::getName).toList();
		String prompt = SYSTEM_PROMPT.formatted(today, today.getDayOfWeek(), categoryTree(all));

		LlmResult result = llm.completeStructured(prompt, text, LlmResult.class);
		List<ExtractedExpense> expenses = validate(result, text, today, categoryNames);

		double overall = expenses.stream().mapToDouble(ExtractedExpense::confidence).min().orElse(0);
		audit.record(userId, AGENT, "message:" + messageId, expenses, overall);
		return new Reading(expenses, person(result == null ? null : result.person(), text));
	}

	/** Someone the message really mentions, in at most a few words; never the user. */
	static String person(String raw, String text) {
		if (raw == null) {
			return null;
		}
		String p = raw.trim().replaceAll("\\s+", " ").replaceFirst("(?i)^(my|mera|meri|mere) ", "");
		String lower = p.toLowerCase(java.util.Locale.ROOT);
		if (p.isEmpty() || p.length() > 40 || !p.matches("[\\p{L}\\p{M}][\\p{L}\\p{M} .'-]*")
				|| java.util.Set.of("me", "i", "myself", "self", "mujhe", "main", "null", "none").contains(lower)) {
			return null;
		}
		// Only what is in the message: the last word is enough ("my friend" for "my friend's").
		String[] words = lower.split(" ");
		return text.toLowerCase(java.util.Locale.ROOT).contains(words[words.length - 1]) ? p : null;
	}

	/** "Food: Groceries, Eating out, ..." one top-level category per line, in seeding order. */
	static String categoryTree(List<Category> all) {
		StringBuilder tree = new StringBuilder();
		for (Category top : all) {
			if (top.getParent() != null) {
				continue;
			}
			List<String> children = all.stream()
				.filter(c -> c.getParent() != null && c.getParent().getName().equals(top.getName()))
				.map(Category::getName)
				.toList();
			tree.append(top.getName());
			if (!children.isEmpty()) {
				tree.append(": ").append(String.join(", ", children));
			}
			tree.append('\n');
		}
		return tree.toString().stripTrailing();
	}

	static List<ExtractedExpense> validate(LlmResult result, String text, LocalDate today, List<String> categoryNames) {
		List<ExtractedExpense> out = new ArrayList<>();
		if (result == null || result.expenses() == null) {
			return out;
		}
		for (LlmResult.Item item : result.expenses()) {
			if (item == null) {
				continue;
			}
			List<String> issues = new ArrayList<>();
			double confidence = item.confidence() == null ? 0.5 : clamp(item.confidence());

			BigDecimal amount = item.amount() == null ? null
					: BigDecimal.valueOf(item.amount()).setScale(2, RoundingMode.HALF_UP);
			if (amount != null && (amount.signum() <= 0 || amount.compareTo(MAX_AMOUNT) > 0)) {
				issues.add("amount out of range");
				amount = null;
			}
			if (amount == null) {
				issues.add("no amount");
				confidence = Math.min(confidence, 0.3);
			}
			else if (!amountAppearsIn(amount, text)) {
				issues.add("amount not found in message");
				confidence = Math.min(confidence, 0.5);
			}

			String merchant = clean(item.merchant(), 200);
			if (merchant == null) {
				issues.add("no merchant");
				confidence = Math.min(confidence, 0.6);
			}

			LocalDate date = today;
			if (item.date() != null && !item.date().isBlank()) {
				try {
					date = LocalDate.parse(item.date().trim());
				}
				catch (DateTimeParseException e) {
					issues.add("unreadable date");
					confidence = Math.min(confidence, 0.6);
				}
			}
			if (date.isAfter(today)) {
				issues.add("future date");
				date = today;
				confidence = Math.min(confidence, 0.6);
			}
			else if (date.isBefore(today.minusYears(1))) {
				issues.add("date over a year ago");
				confidence = Math.min(confidence, 0.6);
			}

			String currency = item.currency() == null || item.currency().isBlank() ? "INR"
					: item.currency().trim().toUpperCase(Locale.ROOT);
			if (!currency.matches("[A-Z]{3}")) {
				issues.add("unknown currency");
				currency = "INR";
			}

			String category = categoryNames.stream()
				.filter(n -> n.equalsIgnoreCase(item.category() == null ? "" : item.category().trim()))
				.findFirst().orElse(null);

			out.add(new ExtractedExpense(amount, currency, merchant, date, paymentMode(item.paymentMode()), category,
					round(confidence), List.copyOf(issues)));
		}
		return out;
	}

	/**
	 * Guards against invented amounts: if the message has digits, the amount must be one of
	 * its numbers, unless a multiplier word explains the conversion ("1.5k", "do sau").
	 */
	static boolean amountAppearsIn(BigDecimal amount, String text) {
		if (text == null || !text.matches("(?s).*\\d.*") || MULTIPLIER_WORDS.matcher(text).find()) {
			return true;
		}
		String digitsOnly = text.replaceAll("(?<=\\d),(?=\\d)", "");
		var numbers = Pattern.compile("\\d+(?:\\.\\d+)?").matcher(digitsOnly);
		while (numbers.find()) {
			if (new BigDecimal(numbers.group()).compareTo(amount) == 0) {
				return true;
			}
		}
		return false;
	}

	private static PaymentMode paymentMode(String value) {
		if (value == null) {
			return null;
		}
		try {
			return PaymentMode.valueOf(value.trim().toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static String clean(String value, int max) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String v = value.trim().replaceAll("\\s+", " ");
		return v.length() > max ? v.substring(0, max) : v;
	}

	private static double clamp(double v) {
		return Math.max(0, Math.min(1, v));
	}

	private static double round(double v) {
		return Math.round(v * 100) / 100.0;
	}
}
