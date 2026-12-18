package com.moneyguard.testsupport;

import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.moneyguard.auth.LoginCodeStore;
import com.moneyguard.auth.RateLimiter;

/** Login codes and rate-limit counters for tests, so they do not need a Redis server. */
public class InMemoryAuthStores implements LoginCodeStore, RateLimiter {

	public final Map<String, UUID> codes = new ConcurrentHashMap<>();
	private final Map<String, Integer> uses = new ConcurrentHashMap<>();

	@Override
	public void save(String codeHash, UUID userId, Duration ttl) {
		codes.put(codeHash, userId);
	}

	@Override
	public Optional<UUID> take(String codeHash) {
		return Optional.ofNullable(codes.remove(codeHash));
	}

	@Override
	public boolean tryUse(String key, int limit, Duration window) {
		return uses.merge(key, 1, Integer::sum) <= limit;
	}

	public void clear() {
		codes.clear();
		uses.clear();
	}
}
