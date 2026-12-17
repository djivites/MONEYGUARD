package com.moneyguard.testsupport;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.moneyguard.conversation.PendingExpense;
import com.moneyguard.conversation.PendingExpenseStore;

/** Draft storage for tests, so they do not need a Redis server. */
public class InMemoryPendingExpenseStore implements PendingExpenseStore {

	public final Map<String, PendingExpense> drafts = new ConcurrentHashMap<>();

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
}
