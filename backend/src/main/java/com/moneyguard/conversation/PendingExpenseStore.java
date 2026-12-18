package com.moneyguard.conversation;

import java.time.Duration;
import java.util.Optional;

/** Short-lived storage for expenses awaiting confirmation. */
public interface PendingExpenseStore {

	/** Unconfirmed drafts disappear after this long. */
	Duration TTL = Duration.ofHours(24);

	void save(PendingExpense pending);

	Optional<PendingExpense> find(String token);

	void delete(String token);
}
