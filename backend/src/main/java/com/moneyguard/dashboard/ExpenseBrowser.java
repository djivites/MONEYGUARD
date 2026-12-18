package com.moneyguard.dashboard;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.moneyguard.agents.CategorizerAgent;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.dashboard.ExpenseController.CategoryOption;
import com.moneyguard.dashboard.ExpenseController.ExpenseEdit;
import com.moneyguard.dashboard.ExpenseController.ExpensePage;
import com.moneyguard.dashboard.ExpenseController.ExpenseRow;
import com.moneyguard.transactions.ExpenseService;
import com.moneyguard.transactions.Transaction;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.UserRepository;

import jakarta.persistence.criteria.Predicate;

/** Finds, edits and deletes expenses for the dashboard; every query is limited to the owner. */
@Service
class ExpenseBrowser {

	private static final LocalDate EARLIEST = LocalDate.of(2000, 1, 1);
	private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("txnDate"), Sort.Order.desc("createdAt"),
			Sort.Order.desc("id"));

	/** All parts are optional. A top-level category includes its sub-categories; dates are inclusive. */
	record Filter(LocalDate from, LocalDate to, Long categoryId, String text) {
	}

	private final TransactionRepository transactions;
	private final ExpenseService expenses;
	private final CategoryRepository categories;
	private final CategorizerAgent categorizer;
	private final UserRepository users;

	ExpenseBrowser(TransactionRepository transactions, ExpenseService expenses, CategoryRepository categories,
			CategorizerAgent categorizer, UserRepository users) {
		this.transactions = transactions;
		this.expenses = expenses;
		this.categories = categories;
		this.categorizer = categorizer;
		this.users = users;
	}

	@Transactional(readOnly = true)
	ExpensePage search(UUID userId, Filter filter, int page, int size) {
		Page<Transaction> found = transactions.findAll(matching(userId, filter),
				PageRequest.of(page, size, NEWEST_FIRST));
		return new ExpensePage(found.map(ExpenseBrowser::row).getContent(), page, size, found.getTotalElements());
	}

	@Transactional
	ExpenseRow edit(UUID userId, UUID id, ExpenseEdit edit) {
		Transaction t = transactions.findByIdAndUser_Id(id, userId).orElseThrow(ExpenseBrowser::notFound);
		Category category = categories.findById(edit.categoryId())
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown category."));
		LocalDate today = LocalDate.now(ZoneId.of(users.findById(userId).orElseThrow().getTimezone()));
		if (edit.date().isAfter(today) || edit.date().isBefore(EARLIEST)) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The date can't be in the future.");
		}
		boolean recategorized = t.getCategory() == null || !t.getCategory().getId().equals(category.getId());
		t.setAmount(edit.amount());
		t.setMerchant(blankToNull(edit.merchant()));
		t.setCategory(category);
		t.setTxnDate(edit.date());
		t.setPaymentMode(edit.paymentMode());
		t.setNote(blankToNull(edit.note()));
		if (recategorized) {
			categorizer.learn(userId, t.getMerchant(), category); // same as the bot's Category button
		}
		return row(t);
	}

	void delete(UUID userId, UUID id) {
		expenses.undo(userId, id).orElseThrow(ExpenseBrowser::notFound);
	}

	@Transactional(readOnly = true)
	List<CategoryOption> categories() {
		return categories.findAllByOrderByIdAsc().stream()
			.map(c -> new CategoryOption(c.getId(), c.getName(), c.getParent() == null ? null : c.getParent().getId()))
			.toList();
	}

	private static Specification<Transaction> matching(UUID userId, Filter f) {
		return (t, query, cb) -> {
			List<Predicate> all = new ArrayList<>();
			all.add(cb.equal(t.get("user").get("id"), userId));
			if (f.from() != null) {
				all.add(cb.greaterThanOrEqualTo(t.get("txnDate"), f.from()));
			}
			if (f.to() != null) {
				all.add(cb.lessThanOrEqualTo(t.get("txnDate"), f.to()));
			}
			if (f.categoryId() != null) {
				all.add(cb.or(cb.equal(t.get("category").get("id"), f.categoryId()),
						cb.equal(t.get("category").get("parent").get("id"), f.categoryId())));
			}
			String text = blankToNull(f.text());
			if (text != null) {
				String like = "%" + text.toLowerCase(Locale.ROOT).replaceAll("([\\\\%_])", "\\\\$1") + "%";
				all.add(cb.or(cb.like(cb.lower(t.get("merchant")), like, '\\'),
						cb.like(cb.lower(t.get("note")), like, '\\')));
			}
			return cb.and(all.toArray(Predicate[]::new));
		};
	}

	private static ExpenseRow row(Transaction t) {
		Category c = t.getCategory();
		return new ExpenseRow(t.getId(), t.getAmount(), t.getCurrency(), t.getMerchant(), c == null ? null : c.getId(),
				c == null ? null : c.getName(), t.getTxnDate(), t.getPaymentMode(), Objects.requireNonNullElse(t.getNote(), ""));
	}

	private static String blankToNull(String s) {
		return s == null || s.isBlank() ? null : s.trim();
	}

	private static ResponseStatusException notFound() {
		return new ResponseStatusException(HttpStatus.NOT_FOUND, "That expense no longer exists.");
	}
}
