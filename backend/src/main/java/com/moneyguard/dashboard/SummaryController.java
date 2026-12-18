package com.moneyguard.dashboard;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.moneyguard.auth.CurrentUser;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.transactions.TransactionRepository.CategoryTotal;
import com.moneyguard.transactions.TransactionRepository.CurrencyTotal;
import com.moneyguard.users.UserRepository;

/** Totals for one month. The database does every sum; amounts in other currencies are never mixed in. */
@RestController
class SummaryController {

	static final int TREND_MONTHS = 6;
	private static final String RUPEES = "INR";

	record MonthTotal(YearMonth month, BigDecimal total) {
	}

	/**
	 * @param previousTotal   spending in the month before, for a fair comparison only up to the same
	 *                        day when {@code month} is still running
	 * @param previousThrough the last day counted in {@code previousTotal}
	 * @param categories      top-level categories, largest first
	 * @param trend           this month and the five before it, oldest first, months without spending as 0
	 * @param otherCurrencies spending not in rupees, which the other figures leave out
	 */
	record Summary(YearMonth month, BigDecimal total, long count, BigDecimal previousTotal, LocalDate previousThrough,
			List<CategoryTotal> categories, List<MonthTotal> trend, List<CurrencyTotal> otherCurrencies) {
	}

	private final TransactionRepository transactions;
	private final UserRepository users;

	SummaryController(TransactionRepository transactions, UserRepository users) {
		this.transactions = transactions;
		this.users = users;
	}

	@Transactional(readOnly = true)
	@GetMapping("/api/summary")
	public Summary summary(@CurrentUser UUID userId, @RequestParam(required = false) YearMonth month) {
		LocalDate today = LocalDate.now(ZoneId.of(users.findById(userId).orElseThrow().getTimezone()));
		YearMonth shown = month == null ? YearMonth.from(today) : month;
		LocalDate first = shown.atDay(1);
		LocalDate last = shown.atEndOfMonth();

		List<CurrencyTotal> byCurrency = transactions.totalsByCurrency(userId, first, last);
		CurrencyTotal rupees = byCurrency.stream().filter(c -> c.currency().equals(RUPEES)).findFirst()
			.orElse(new CurrencyTotal(RUPEES, BigDecimal.ZERO, 0));

		YearMonth before = shown.minusMonths(1);
		LocalDate through = shown.equals(YearMonth.from(today))
				? before.atDay(Math.min(today.getDayOfMonth(), before.lengthOfMonth())) : before.atEndOfMonth();

		return new Summary(shown, rupees.total(), rupees.count(),
				transactions.total(userId, RUPEES, before.atDay(1), through), through,
				transactions.totalsByCategory(userId, RUPEES, first, last), trend(userId, shown),
				byCurrency.stream().filter(c -> !c.currency().equals(RUPEES)).toList());
	}

	private List<MonthTotal> trend(UUID userId, YearMonth last) {
		YearMonth start = last.minusMonths(TREND_MONTHS - 1);
		Map<YearMonth, BigDecimal> totals = new HashMap<>();
		transactions.totalsByMonth(userId, RUPEES, start.atDay(1), last.atEndOfMonth())
			.forEach(m -> totals.put(YearMonth.of(m.year(), m.month()), m.total()));
		List<MonthTotal> out = new ArrayList<>();
		for (YearMonth m = start; !m.isAfter(last); m = m.plusMonths(1)) {
			out.add(new MonthTotal(m, totals.getOrDefault(m, BigDecimal.ZERO)));
		}
		return out;
	}
}
