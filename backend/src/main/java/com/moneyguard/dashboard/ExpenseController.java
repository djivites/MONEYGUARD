package com.moneyguard.dashboard;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.moneyguard.auth.CurrentUser;
import com.moneyguard.transactions.PaymentMode;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The logged-in user's expenses. Other users' ids answer 404, like ids that do not exist. */
@RestController
class ExpenseController {

	record ExpenseRow(UUID id, BigDecimal amount, String currency, String merchant, Long categoryId, String category,
			LocalDate date, PaymentMode paymentMode, String note) {
	}

	record ExpensePage(List<ExpenseRow> items, int page, int size, long total) {
	}

	/** Every editable field; the currency stays as it was logged. */
	record ExpenseEdit(
			@NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
			@Size(max = 200) String merchant,
			@NotNull Long categoryId,
			@NotNull LocalDate date,
			PaymentMode paymentMode,
			@Size(max = 500) String note) {
	}

	record CategoryOption(Long id, String name, Long parentId) {
	}

	private final ExpenseBrowser expenses;

	ExpenseController(ExpenseBrowser expenses) {
		this.expenses = expenses;
	}

	@GetMapping("/api/expenses")
	ExpensePage list(@CurrentUser UUID userId, @RequestParam(required = false) LocalDate from,
			@RequestParam(required = false) LocalDate to, @RequestParam(required = false) Long categoryId,
			@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "25") int size) {
		return expenses.search(userId, new ExpenseBrowser.Filter(from, to, categoryId, q), Math.max(page, 0),
				Math.clamp(size, 1, 100));
	}

	@PutMapping("/api/expenses/{id}")
	ExpenseRow edit(@CurrentUser UUID userId, @PathVariable UUID id, @Valid @RequestBody ExpenseEdit edit) {
		return expenses.edit(userId, id, edit);
	}

	@DeleteMapping("/api/expenses/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@CurrentUser UUID userId, @PathVariable UUID id) {
		expenses.delete(userId, id);
	}

	@GetMapping("/api/categories")
	List<CategoryOption> categories() {
		return expenses.categories();
	}
}
