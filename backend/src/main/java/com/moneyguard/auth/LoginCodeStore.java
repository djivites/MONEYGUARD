package com.moneyguard.auth;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/** Short-lived login codes, kept only as hashes. */
public interface LoginCodeStore {

	void save(String codeHash, UUID userId, Duration ttl);

	/** Returns the owner and removes the code in one step, so a code can never be used twice. */
	Optional<UUID> take(String codeHash);
}
