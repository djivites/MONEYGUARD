package com.moneyguard.auth;

import java.time.Duration;

public interface RateLimiter {

	/** Counts one use of {@code key}; false once more than {@code limit} happen within the window. */
	boolean tryUse(String key, int limit, Duration window);
}
