package com.moneyguard.budgets;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.common.Money;
import com.moneyguard.insights.SpendingFilter;
import com.moneyguard.insights.SpendingRepository;
import com.moneyguard.transactions.ExpenseView;
import com.moneyguard.transactions.TransactionRepository.CurrencyTotal;
import com.moneyguard.users.UserRepository;

/** Monthly budgets and how much of them is used. The database adds up the spending. */
@Service
public class BudgetService {

	/** Warn once this share of a budget is used. */
	static final int WARN_PERCENT = 80;

	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	/** @param name the category, or "Total" for the budget over everything */
	public record Status(String name, BigDecimal limit, BigDecimal spent) {

		public int percent() {
			return spent.multiply(HUNDRED).divide(limit, 0, RoundingMode.DOWN).intValue();
		}

		/** "Food: ₹4,000 of ₹5,000 (80%)". */
		public String line() {
			return name + ": " + Money.format(spent, Money.RUPEES) + " of " + Money.format(limit, Money.RUPEES) + " ("
					+ percent() + "%)";
		}
	}

	private final BudgetRepository budgets;
	private final SpendingRepository spending;
	private final CategoryRepository categories;
	private final UserRepository users;

	BudgetService(BudgetRepository budgets, SpendingRepository spending, CategoryRepository categories,
			UserRepository users) {
		this.budgets = budgets;
		this.spending = spending;
		this.categories = categories;
		this.users = users;
	}

	/** Sets or replaces a budget; a null category means all spending. */
	@Transactional
	public Status set(UUID userId, Category category, BigDecimal amount, LocalDate today) {
		Budget budget = find(userId, category)
			.orElseGet(() -> new Budget(users.getReferenceById(userId), category, amount));
		budget.setAmount(amount);
		return status(userId, budgets.save(budget), today);
	}

	/** Returns false if there was no such budget. */
	@Transactional
	public boolean remove(UUID userId, Category category) {
		Optional<Budget> budget = find(userId, category);
		budget.ifPresent(budgets::delete);
		return budget.isPresent();
	}

	/** All budgets with this month's spending. */
	@Transactional(readOnly = true)
	public List<Status> all(UUID userId, LocalDate today) {
		return budgets.findByUser_IdOrderByIdAsc(userId).stream().map(b -> status(userId, b, today)).toList();
	}

	/**
	 * What to tell the user right after this expense was saved: one line for each budget it pushed
	 * past 80% or past its limit. Empty when nothing was crossed, so the user is not nagged.
	 */
	@Transactional(readOnly = true)
	public String warnings(UUID userId, ExpenseView saved, LocalDate today) {
		if (!Money.RUPEES.equals(saved.currency()) || !YearMonth.from(saved.date()).equals(YearMonth.from(today))) {
			return "";
		}
		StringBuilder out = new StringBuilder();
		for (Budget budget : budgets.findByUser_IdOrderByIdAsc(userId)) {
			if (!covers(budget, saved.category())) {
				continue;
			}
			Status now = status(userId, budget, today);
			BigDecimal before = now.spent().subtract(saved.amount());
			if (now.spent().compareTo(now.limit()) > 0 && before.compareTo(now.limit()) <= 0) {
				out.append("\n🚨 Over your ").append(label(now)).append(" budget: ")
					.append(Money.format(now.spent(), Money.RUPEES)).append(" of ")
					.append(Money.format(now.limit(), Money.RUPEES)).append(" this month.");
			}
			else if (now.spent().compareTo(now.limit()) <= 0 && reaches(now.spent(), now.limit())
					&& !reaches(before, now.limit())) {
				out.append("\n⚠️ ").append(now.percent()).append("% of your ").append(label(now))
					.append(" budget used, ").append(Money.format(now.limit().subtract(now.spent()), Money.RUPEES))
					.append(" left this month.");
			}
		}
		return out.toString();
	}

	private static boolean reaches(BigDecimal spent, BigDecimal limit) {
		return spent.multiply(HUNDRED).compareTo(limit.multiply(BigDecimal.valueOf(WARN_PERCENT))) >= 0;
	}

	private static String label(Status s) {
		return s.name().equals("Total") ? "total" : s.name();
	}

	private boolean covers(Budget budget, String categoryName) {
		if (budget.getCategory() == null) {
			return true;
		}
		String wanted = budget.getCategory().getName();
		return categoryName != null && categories.findAllByOrderByIdAsc().stream()
			.filter(c -> c.getName().equals(categoryName))
			.anyMatch(c -> c.getName().equals(wanted) || c.getParent() != null && c.getParent().getName().equals(wanted));
	}

	private Optional<Budget> find(UUID userId, Category category) {
		Long id = category == null ? null : category.getId();
		return budgets.findByUser_IdOrderByIdAsc(userId).stream()
			.filter(b -> Objects.equals(b.getCategory() == null ? null : b.getCategory().getId(), id)).findFirst();
	}

	private Status status(UUID userId, Budget budget, LocalDate today) {
		YearMonth month = YearMonth.from(today);
		List<Long> ids = new ArrayList<>();
		if (budget.getCategory() != null) {
			ids.add(budget.getCategory().getId());
			categories.findByParent_IdOrderByIdAsc(budget.getCategory().getId()).forEach(c -> ids.add(c.getId()));
		}
		BigDecimal spent = spending
			.totals(new SpendingFilter(userId, month.atDay(1), month.atEndOfMonth(), ids, null, null)).stream()
			.filter(t -> t.currency().equals(Money.RUPEES)).map(CurrencyTotal::total).findFirst().orElse(BigDecimal.ZERO);
		return new Status(budget.getCategory() == null ? "Total" : budget.getCategory().getName(), budget.getAmount(),
				spent);
	}
}
