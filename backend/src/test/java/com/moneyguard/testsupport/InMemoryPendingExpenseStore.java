package com.moneyguard.testsupport;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.moneyguard.conversation.PendingExpense;
import com.moneyguard.conversation.PendingExpenseStore;

/** Draft storage for tests, so they do not need a Redis server. */
public class InMemoryPendingExpenseStore implements PendingExpenseStore {

	public final Map<String, PendingExpense> drafts = new ConcurrentHashMap<>();
	private final Map<UUID, AwaitedAmount> awaited = new ConcurrentHashMap<>();

	@Override
	public void save(PendingExpense pending) {
		drafts.put(pending.token(), pending);
	}

	@Override
	public Optional<PendingExpense> find(String token) {
		return Optional.ofNullable(drafts.get(token));
	}

	@Override
	public void delete(String token) {
		drafts.remove(token);
	}

	@Override
	public void awaitAmount(UUID userId, AwaitedAmount amount) {
		awaited.put(userId, amount);
	}

	@Override
	public Optional<AwaitedAmount> awaitedAmount(UUID userId) {
		return Optional.ofNullable(awaited.get(userId));
	}

	@Override
	public void stopAwaitingAmount(UUID userId) {
		awaited.remove(userId);
	}
}
