package com.moneyguard.testsupport;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.moneyguard.conversation.SplitFollowUp;

/** Keeps unsure messages about friends for tests, so they do not need a Redis server. */
public class InMemorySplitFollowUp implements SplitFollowUp {

	private final Map<UUID, String> kept = new ConcurrentHashMap<>();

	@Override
	public void remember(UUID userId, String text) {
		if (text.length() <= MAX_LENGTH) {
			kept.put(userId, text);
		}
	}

	@Override
	public boolean waiting(UUID userId) {
		return kept.containsKey(userId);
	}

	@Override
	public Optional<String> take(UUID userId) {
		return Optional.ofNullable(kept.remove(userId));
	}
}
