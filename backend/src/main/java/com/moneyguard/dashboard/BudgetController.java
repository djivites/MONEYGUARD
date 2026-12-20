package com.moneyguard.dashboard;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.moneyguard.auth.CurrentUser;
import com.moneyguard.budgets.BudgetService;
import com.moneyguard.users.UserRepository;

/** The budgets set in the chat, with this month's spending. They are changed only in the chat. */
@RestController
class BudgetController {

	/** @param name the category, or "Total" for the budget over everything */
	record BudgetView(String name, BigDecimal limit, BigDecimal spent) {
	}

	private final BudgetService budgets;
	private final UserRepository users;

	BudgetController(BudgetService budgets, UserRepository users) {
		this.budgets = budgets;
		this.users = users;
	}

	@GetMapping("/api/budgets")
	List<BudgetView> list(@CurrentUser UUID userId) {
		LocalDate today = LocalDate.now(ZoneId.of(users.findById(userId).orElseThrow().getTimezone()));
		return budgets.all(userId, today).stream().map(b -> new BudgetView(b.name(), b.limit(), b.spent())).toList();
	}
}
