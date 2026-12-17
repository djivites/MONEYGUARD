package com.moneyguard.transactions;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.IntegrationTest;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

@IntegrationTest
class ExpenseServiceIntegrationTest {

	@Autowired ExpenseService expenses;
	@Autowired TransactionRepository transactions;
	@Autowired CategoryRepository categories;
	@Autowired UserRepository users;

	private UUID owner;
	private UUID stranger;
	private Category eatingOut;

	@BeforeEach
	void setUp() {
		owner = users.save(new User()).getId();
		stranger = users.save(new User()).getId();
		eatingOut = categories.findByNameIgnoreCase("Eating out").orElseThrow();
	}

	@Test
	void recordsAnExpense() {
		ExpenseView saved = expenses.record(owner, lunch(), eatingOut, null);

		assertThat(saved.amount()).isEqualByComparingTo("250");
		assertThat(saved.category()).isEqualTo("Eating out");
		assertThat(transactions.countByUser_Id(owner)).isEqualTo(1);
	}

	@Test
	void onlyTheOwnerCanUndo() {
		ExpenseView saved = expenses.record(owner, lunch(), eatingOut, null);

		assertThat(expenses.undo(stranger, saved.id())).isEmpty();
		assertThat(transactions.countByUser_Id(owner)).isEqualTo(1);

		assertThat(expenses.undo(owner, saved.id())).isPresent();
		assertThat(transactions.countByUser_Id(owner)).isZero();
		assertThat(expenses.undo(owner, saved.id())).isEmpty();
	}

	@Test
	void undoLastRemovesTheNewestEntry() {
		expenses.record(owner, lunch(), eatingOut, null);
		ExpenseView second = expenses.record(owner,
				new ExpenseService.NewExpense(new BigDecimal("20"), "INR", "tea", LocalDate.now(), null, 0.9),
				eatingOut, null);

		assertThat(expenses.undoLast(owner)).map(ExpenseView::id).contains(second.id());
		assertThat(transactions.countByUser_Id(owner)).isEqualTo(1);
	}

	@Test
	void onlyTheOwnerCanChangeTheCategory() {
		ExpenseView saved = expenses.record(owner, lunch(), eatingOut, null);
		Category groceries = categories.findByNameIgnoreCase("Groceries").orElseThrow();

		assertThat(expenses.changeCategory(stranger, saved.id(), groceries)).isEmpty();
		assertThat(expenses.changeCategory(owner, saved.id(), groceries)).map(ExpenseView::category)
			.contains("Groceries");
	}

	private static ExpenseService.NewExpense lunch() {
		return new ExpenseService.NewExpense(new BigDecimal("250"), "INR", "lunch", LocalDate.now(),
				PaymentMode.UPI, 0.95);
	}
}
