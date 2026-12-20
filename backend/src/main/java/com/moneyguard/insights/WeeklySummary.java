package com.moneyguard.insights;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.moneyguard.budgets.BudgetService;
import com.moneyguard.budgets.BudgetService.Status;
import com.moneyguard.common.Money;
import com.moneyguard.insights.SpendingRepository.Share;
import com.moneyguard.transactions.ExpenseView;
import com.moneyguard.transactions.TransactionRepository.CurrencyTotal;

/** Writes the summary of seven days from database totals (FR-12). No AI is involved. */
@Component
public class WeeklySummary {

	static final String DISCLAIMER = "ℹ️ For your information only, not financial advice.";

	private final SpendingRepository spending;
	private final BudgetService budgets;

	WeeklySummary(SpendingRepository spending, BudgetService budgets) {
		this.spending = spending;
		this.budgets = budgets;
	}

	/** The seven days from {@code from}; empty if nothing was spent in them. */
	@Transactional(readOnly = true)
	public Optional<String> write(UUID userId, LocalDate from, LocalDate today) {
		LocalDate to = from.plusDays(6);
		SpendingFilter week = SpendingFilter.everything(userId, from, to);
		List<CurrencyTotal> totals = spending.totals(week);
		if (totals.isEmpty()) {
			return Optional.empty();
		}
		CurrencyTotal main = SpendingAnswers.main(totals);
		SpendingFilter weekBefore = week.during(from.minusDays(7), from.minusDays(1));
		BigDecimal before = spending.totals(weekBefore).stream().filter(t -> t.currency().equals(main.currency()))
			.map(CurrencyTotal::total).findFirst().orElse(BigDecimal.ZERO);
		List<Share> categories = spending.byCategory(week, main.currency());

		StringBuilder text = new StringBuilder("📊 Your week, " + Period.range(from, to, today) + "\n");
		text.append("You spent ").append(SpendingAnswers.money(main)).append(" in ")
			.append(SpendingAnswers.count(main.count())).append(before.signum() == 0 ? "" : ", " + difference(main, before))
			.append(".").append(SpendingAnswers.others(totals, main)).append("\n\n");
		text.append(categories.stream().limit(3)
			.map(s -> "• " + name(s) + ": " + Money.format(s.total(), main.currency()))
			.collect(Collectors.joining("\n"))).append("\n\n");

		ExpenseView biggest = spending.biggest(week, main.currency(), Limit.of(1)).getFirst();
		text.append("Biggest: ").append(SpendingAnswers.row(biggest, today)).append("\n");
		if (before.signum() > 0) {
			risen(categories, spending.byCategory(weekBefore, main.currency()), main.currency())
				.ifPresent(line -> text.append(line).append("\n"));
		}
		List<Status> status = budgets.all(userId, today);
		if (!status.isEmpty()) {
			text.append("\n🎯 Budgets this month\n")
				.append(status.stream().map(s -> "• " + s.line()).collect(Collectors.joining("\n"))).append("\n");
		}
		return Optional.of(text.append("\n").append(DISCLAIMER).toString());
	}

	private static String difference(CurrencyTotal now, BigDecimal before) {
		BigDecimal change = now.total().subtract(before);
		return change.signum() == 0 ? "the same as the week before"
				: Money.format(change.abs(), now.currency()) + (change.signum() > 0 ? " more" : " less")
						+ " than the week before";
	}

	/** The category that grew the most, if any did. */
	private static Optional<String> risen(List<Share> now, List<Share> before, String currency) {
		Map<String, BigDecimal> earlier = new HashMap<>();
		before.forEach(s -> earlier.put(name(s), s.total()));
		String top = null;
		BigDecimal most = BigDecimal.ZERO;
		for (Share s : now) {
			BigDecimal rise = s.total().subtract(earlier.getOrDefault(name(s), BigDecimal.ZERO));
			if (rise.compareTo(most) > 0) {
				most = rise;
				top = name(s);
			}
		}
		return top == null ? Optional.empty() : Optional.of("Rose the most: " + top + ", up " + Money.format(most, currency));
	}

	private static String name(Share s) {
		return s.name() == null ? "No category" : s.name();
	}
}
