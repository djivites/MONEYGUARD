package com.moneyguard.transactions;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.moneyguard.categories.Category;
import com.moneyguard.messaging.InboundMessageRepository;
import com.moneyguard.users.UserRepository;

/**
 * Saves, undoes and re-categorizes expenses. Every change is checked against the owner, so a
 * forged button tap cannot touch another user's data.
 */
@Service
public class ExpenseService {

	/** What to save; amount must be positive. */
	public record NewExpense(BigDecimal amount, String currency, String merchant, LocalDate date,
			PaymentMode paymentMode, double confidence) {
	}

	private final TransactionRepository transactions;
	private final UserRepository users;
	private final InboundMessageRepository messages;

	public ExpenseService(TransactionRepository transactions, UserRepository users,
			InboundMessageRepository messages) {
		this.transactions = transactions;
		this.users = users;
		this.messages = messages;
	}

	@Transactional
	public ExpenseView record(UUID userId, NewExpense expense, Category category, Long sourceMessageId) {
		return record(userId, expense, category, sourceMessageId, null);
	}

	/** @param note shown with the expense, such as "Paid by Rahul"; may be null */
	@Transactional
	public ExpenseView record(UUID userId, NewExpense expense, Category category, Long sourceMessageId, String note) {
		Transaction t = new Transaction(users.getReferenceById(userId), expense.amount(), expense.date());
		t.setCurrency(expense.currency());
		t.setMerchant(expense.merchant());
		t.setCategory(category);
		t.setPaymentMode(expense.paymentMode());
		t.setNote(note == null || note.length() <= 500 ? note : note.substring(0, 500));
		t.setConfidence(BigDecimal.valueOf(expense.confidence()).setScale(2, RoundingMode.HALF_UP));
		if (sourceMessageId != null && messages.existsById(sourceMessageId)) {
			t.setSourceMessage(messages.getReferenceById(sourceMessageId));
		}
		return ExpenseView.of(transactions.save(t));
	}

	@Transactional(readOnly = true)
	public Optional<ExpenseView> find(UUID userId, UUID transactionId) {
		return transactions.findByIdAndUser_Id(transactionId, userId).map(ExpenseView::of);
	}

	/** Deletes the user's transaction (FR-6, FR-14 per entry); empty if not theirs or already gone. */
	@Transactional
	public Optional<ExpenseView> undo(UUID userId, UUID transactionId) {
		return transactions.findByIdAndUser_Id(transactionId, userId).map(t -> {
			ExpenseView view = ExpenseView.of(t);
			transactions.delete(t);
			return view;
		});
	}

	/** Deletes the user's most recently saved transaction. */
	@Transactional
	public Optional<ExpenseView> undoLast(UUID userId) {
		return transactions.findFirstByUser_IdOrderByCreatedAtDesc(userId).map(t -> {
			ExpenseView view = ExpenseView.of(t);
			transactions.delete(t);
			return view;
		});
	}

	@Transactional
	public Optional<ExpenseView> changeCategory(UUID userId, UUID transactionId, Category category) {
		return transactions.findByIdAndUser_Id(transactionId, userId).map(t -> {
			t.setCategory(category);
			return ExpenseView.of(t);
		});
	}
}
