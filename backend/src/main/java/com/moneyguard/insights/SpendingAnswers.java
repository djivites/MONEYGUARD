package com.moneyguard.insights;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import com.moneyguard.agents.SpendingQuestion;
import com.moneyguard.agents.SpendingQuestion.Kind;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.common.Money;
import com.moneyguard.insights.SpendingRepository.Share;
import com.moneyguard.transactions.ExpenseView;
import com.moneyguard.transactions.TransactionRepository.CurrencyTotal;

/**
 * Answers a {@link SpendingQuestion}. Every total comes from a database query and the sentences are
 * written here, so an answer can never contain a number the AI made up. Rupees are never added to
 * other currencies.
 */
@Component
class SpendingAnswers {

	static final String NOT_ABOUT_SPENDING = """
			I can only answer questions about the expenses you've logged, like:
			• how much did I spend on food this month?
			• where does most of my money go?
			• biggest expenses last week
			• did I spend more than last month?""";

	private final SpendingRepository spending;
	private final CategoryRepository categories;

	SpendingAnswers(SpendingRepository spending, CategoryRepository categories) {
		this.spending = spending;
		this.categories = categories;
	}

	String answer(UUID userId, SpendingQuestion q, LocalDate today) {
		if (q.kind() == Kind.OTHER) {
			return NOT_ABOUT_SPENDING;
		}
		SpendingFilter filter = new SpendingFilter(userId, q.from(), q.to(), idsOf(q.category()), q.merchant(),
				q.paymentMode());
		List<CurrencyTotal> totals = spending.totals(filter);
		String what = subject(q);
		String when = Period.name(q.from(), q.to(), today);
		if (totals.isEmpty() && q.kind() != Kind.COMPARE) {
			return "No expenses" + what + " " + when + ".";
		}
		CurrencyTotal main = main(totals);
		String plus = others(totals, main);
		return switch (q.kind()) {
			case TOTAL -> "You spent " + money(main) + what + " " + when + ", in " + count(main.count()) + "." + plus;
			case BY_CATEGORY -> {
				List<Share> shares = q.category() == null ? spending.byCategory(filter, main.currency())
						: spending.bySubCategory(filter, main.currency());
				yield "You spent " + money(main) + what + " " + when + ":\n" + lines(shares, main) + plus;
			}
			case TOP_SHOPS -> "Where you spent the most" + what + " " + when + ":\n"
					+ lines(spending.topShops(filter, main.currency(), Limit.of(q.limit())), main) + plus;
			case BIGGEST -> "Your biggest expenses" + what + " " + when + ":\n"
					+ rows(spending.biggest(filter, main.currency(), Limit.of(q.limit())), today) + plus;
			case LIST -> {
				long all = totals.stream().mapToLong(CurrencyTotal::count).sum();
				List<ExpenseView> latest = spending.latest(filter, Limit.of(q.limit()));
				yield (latest.size() < all ? "Your latest " + latest.size() + " of " + all + " expenses" : "Your expenses")
						+ what + " " + when + ":\n" + rows(latest, today);
			}
			case DAILY_AVERAGE -> average(userId, q, main, what, when, today) + plus;
			case COMPARE -> compare(filter, q, main, what, when, today);
			case OTHER -> NOT_ABOUT_SPENDING;
		};
	}

	/** Counts every day of the period, but for "ever" only from the first expense on. */
	private String average(UUID userId, SpendingQuestion q, CurrencyTotal main, String what, String when,
			LocalDate today) {
		LocalDate from = q.from();
		if (from.equals(SpendingQuestion.EVER)) {
			from = spending.firstDay(userId);
		}
		long days = ChronoUnit.DAYS.between(from, q.to()) + 1;
		BigDecimal perDay = main.total().divide(BigDecimal.valueOf(days), 0, RoundingMode.HALF_UP);
		return "About " + Money.format(perDay, main.currency()) + " a day" + what + " " + when + ": " + money(main)
				+ " over " + days + (days == 1 ? " day." : " days.");
	}

	private String compare(SpendingFilter filter, SpendingQuestion q, CurrencyTotal main, String what, String when,
			LocalDate today) {
		BigDecimal before = spending.totals(filter.during(q.compareFrom(), q.compareTo())).stream()
			.filter(t -> t.currency().equals(main.currency())).map(CurrencyTotal::total).findFirst()
			.orElse(BigDecimal.ZERO);
		String then = Period.name(q.compareFrom(), q.compareTo(), today);
		BigDecimal change = main.total().subtract(before);
		String verdict = change.signum() == 0 ? "Exactly the same"
				: Money.format(change.abs(), main.currency()) + (change.signum() > 0 ? " more" : " less");
		if (change.signum() != 0 && before.signum() > 0) {
			verdict += " (" + change.abs().multiply(BigDecimal.valueOf(100)).divide(before, 0, RoundingMode.HALF_UP) + "%)";
		}
		return verdict + what + ":\n• " + when + ": " + money(main) + "\n• " + then + ": "
				+ Money.format(before, main.currency());
	}

	/** The category itself and everything below it. */
	private List<Long> idsOf(String categoryName) {
		if (categoryName == null) {
			return List.of();
		}
		return categories.findAllByOrderByIdAsc().stream()
			.filter(c -> c.getName().equals(categoryName)
					|| c.getParent() != null && c.getParent().getName().equals(categoryName))
			.map(Category::getId).toList();
	}

	static CurrencyTotal main(List<CurrencyTotal> totals) {
		return totals.stream().filter(t -> t.currency().equals(Money.RUPEES)).findFirst()
			.orElse(totals.isEmpty() ? new CurrencyTotal(Money.RUPEES, BigDecimal.ZERO, 0) : totals.getFirst());
	}

	/** "Plus USD 20 in other currencies." or nothing. */
	static String others(List<CurrencyTotal> totals, CurrencyTotal main) {
		String list = totals.stream().filter(t -> !t.currency().equals(main.currency()))
			.map(SpendingAnswers::money).collect(Collectors.joining(", "));
		return list.isEmpty() ? "" : "\nPlus " + list + ", not included above.";
	}

	static String money(CurrencyTotal t) {
		return Money.format(t.total(), t.currency());
	}

	static String count(long n) {
		return n + (n == 1 ? " expense" : " expenses");
	}

	private static String subject(SpendingQuestion q) {
		String on = q.category() == null ? q.merchant() == null ? "" : " on " + q.merchant()
				: " on " + q.category() + (q.merchant() == null ? "" : " (" + q.merchant() + ")");
		return on + (q.paymentMode() == null ? "" : " by " + q.paymentMode().name().toLowerCase().replace("upi", "UPI"));
	}

	private static String lines(List<Share> shares, CurrencyTotal main) {
		return shares.stream()
			.map(s -> "• " + (s.name() == null ? "No category" : s.name()) + ": "
					+ Money.format(s.total(), main.currency()) + " ("
					+ s.total().multiply(BigDecimal.valueOf(100)).divide(main.total(), 0, RoundingMode.HALF_UP) + "%)")
			.collect(Collectors.joining("\n"));
	}

	private static String rows(List<ExpenseView> expenses, LocalDate today) {
		return expenses.stream().map(e -> "• " + row(e, today)).collect(Collectors.joining("\n"));
	}

	static String row(ExpenseView e, LocalDate today) {
		return Period.day(e.date(), today) + " · " + (e.merchant() == null ? "Expense" : e.merchant()) + " · "
				+ Money.format(e.amount(), e.currency());
	}
}
