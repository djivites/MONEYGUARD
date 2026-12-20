package com.moneyguard.agents;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.moneyguard.agents.SpendingQuestion.Kind;
import com.moneyguard.ai.LlmProvider;
import com.moneyguard.audit.AuditService;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.transactions.PaymentMode;

/**
 * Understands a question about spending (FR-11). The LLM only fills in a {@link SpendingQuestion};
 * it never sees the user's expenses, writes no SQL and calculates nothing. The database answers.
 */
@Component
public class QuestionAgent {

	static final String AGENT = "question";

	static final int MAX_ROWS = 10;

	static final String SYSTEM_PROMPT = """
			You turn a question to an expense tracker in India into a search plan. Do not answer it. The
			question may be English, Hindi or Hinglish.

			Dates (a week runs Monday to Sunday):
			today %s (%s); this week %s to %s; last week %s to %s; this month %s to %s; last month %s to %s

			kind:
			- TOTAL: how much was spent.
			- BY_CATEGORY: how the money is split over categories, or where most of it goes.
			- TOP_SHOPS: which shops or items cost the most.
			- BIGGEST: the largest single expenses.
			- LIST: show expenses, or when something was last bought.
			- COMPARE: more or less than in another period.
			- DAILY_AVERAGE: the average per day.
			- OTHER: not about the user's own recorded spending (advice, income, small talk), or a future period.

			Other fields, null when not asked for:
			- from, to: the period as yyyy-MM-dd, inclusive. Without a stated period use this month; for "ever",
			  "so far in total" or "when did I last ..." leave both null. Copy the dates above where they fit.
			- compareFrom, compareTo: for COMPARE the other period, normally the one just before.
			- category: one name written exactly as listed, only if the question is about that kind of spending
			  ("khana", "food" -> Food; "petrol" -> Fuel). Top-level names include their sub-categories:
			%s
			- merchant: a shop, app, person or single item by name ("Swiggy", "biryani"), in English letters.
			  Never repeat the category here, and prefer a category when one clearly fits.
			- paymentMode: UPI, CASH, CARD, NETBANKING or WALLET.
			- limit: the number of rows asked for.

			If a previous plan is given and the question continues it ("and last month?", "what about
			Swiggy?"), keep what the new question does not change. Otherwise ignore it.""";

	public record LlmQuestion(String kind, String from, String to, String compareFrom, String compareTo,
			String category, String merchant, String paymentMode, Integer limit) {
	}

	private final LlmProvider llm;
	private final AuditService audit;
	private final CategoryRepository categories;

	public QuestionAgent(LlmProvider llm, AuditService audit, CategoryRepository categories) {
		this.llm = llm;
		this.audit = audit;
		this.categories = categories;
	}

	/** @param previous the plan of the question just before, or null */
	public SpendingQuestion understand(UUID userId, long messageId, String text, SpendingQuestion previous,
			LocalDate today) {
		List<Category> all = categories.findAllByOrderByIdAsc();
		LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		YearMonth month = YearMonth.from(today);
		String prompt = SYSTEM_PROMPT.formatted(today, today.getDayOfWeek(), monday, monday.plusDays(6),
				monday.minusDays(7), monday.minusDays(1), month.atDay(1), month.atEndOfMonth(),
				month.minusMonths(1).atDay(1), month.minusMonths(1).atEndOfMonth(), ExtractionAgent.categoryTree(all));
		String request = previous == null ? text : "Previous plan: " + describe(previous) + "\nQuestion: " + text;

		SpendingQuestion question = validate(llm.completeStructured(prompt, request, LlmQuestion.class), text, today,
				all.stream().map(Category::getName).toList());
		audit.record(userId, AGENT, "message:" + messageId, question, null);
		return question;
	}

	static SpendingQuestion validate(LlmQuestion q, String text, LocalDate today, List<String> categoryNames) {
		Kind kind = enumOrNull(Kind.class, q.kind());
		LocalDate from = date(q.from());
		LocalDate to = date(q.to());
		if (from == null) {
			from = SpendingQuestion.EVER;
		}
		if (to == null || to.isAfter(today)) {
			to = today;
		}
		if (kind == null || from.isAfter(to)) { // also a period that has not started yet
			kind = Kind.OTHER;
		}
		String merchant = blankToNull(q.merchant());
		String asked = blankToNull(q.category());
		String category = categoryNames.stream().filter(n -> n.equalsIgnoreCase(asked)).findFirst().orElse(null);
		if (asked != null && category == null && merchant == null) {
			merchant = asked; // never widen the question to all spending because a name is unknown
		}
		if (merchant != null && merchant.equalsIgnoreCase(category)) {
			merchant = null;
		}
		if (merchant != null && category != null && !mentions(text, category)) {
			category = null; // "Swiggy" means all of Swiggy, also what is filed under Groceries
		}
		LocalDate compareFrom = null;
		LocalDate compareTo = null;
		if (kind == Kind.COMPARE) {
			compareFrom = date(q.compareFrom());
			compareTo = date(q.compareTo());
			if (from.equals(SpendingQuestion.EVER)) {
				from = today.withDayOfMonth(1);
			}
			if (compareFrom == null || compareTo == null || compareFrom.isAfter(compareTo)) {
				boolean months = from.getDayOfMonth() == 1;
				compareFrom = months ? from.minusMonths(1) : from.minusDays(ChronoUnit.DAYS.between(from, to) + 1);
				compareTo = from.minusDays(1);
			}
		}
		int limit = q.limit() == null || q.limit() < 1 ? 5 : Math.min(q.limit(), MAX_ROWS);
		return new SpendingQuestion(kind, from, to, compareFrom, compareTo, category, merchant,
				enumOrNull(PaymentMode.class, q.paymentMode()), limit);
	}

	/** Whether a word of the category's name is in the text, so "groceries at DMart" keeps Groceries. */
	private static boolean mentions(String text, String category) {
		String t = text.toLowerCase(Locale.ROOT);
		return Arrays.stream(category.toLowerCase(Locale.ROOT).split(" ")).anyMatch(w -> w.length() > 3 && t.contains(w));
	}

	private static String describe(SpendingQuestion q) {
		return "kind=" + q.kind() + ", from=" + (q.from().equals(SpendingQuestion.EVER) ? null : q.from()) + ", to="
				+ q.to() + ", category=" + q.category() + ", merchant=" + q.merchant() + ", paymentMode="
				+ q.paymentMode();
	}

	private static LocalDate date(String value) {
		try {
			return value == null ? null : LocalDate.parse(value.trim());
		}
		catch (DateTimeParseException e) {
			return null;
		}
	}

	private static <E extends Enum<E>> E enumOrNull(Class<E> type, String value) {
		try {
			return value == null ? null : Enum.valueOf(type, value.trim().toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() || value.trim().equalsIgnoreCase("null") ? null : value.trim();
	}
}
