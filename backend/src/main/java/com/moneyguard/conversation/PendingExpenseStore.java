package com.moneyguard.conversation;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/** Short-lived storage for expenses awaiting confirmation. */
public interface PendingExpenseStore {

	/** Unconfirmed drafts disappear after this long. */
	Duration TTL = Duration.ofHours(24);

	void save(PendingExpense pending);

	Optional<PendingExpense> find(String token);

	void delete(String token);

	/** How long a bare "50" counts as the answer to "✏️ Amount". */
	Duration AMOUNT_TTL = Duration.ofMinutes(10);

	/** The draft whose amount the user is about to send, and the message that shows it. */
	record AwaitedAmount(String token, String messageRef) {
	}

	/** Remembers one awaited amount per user; a newer one replaces it. */
	void awaitAmount(UUID userId, AwaitedAmount awaited);

	Optional<AwaitedAmount> awaitedAmount(UUID userId);

	void stopAwaitingAmount(UUID userId);
}
