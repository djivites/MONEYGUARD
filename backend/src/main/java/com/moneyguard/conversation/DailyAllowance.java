package com.moneyguard.conversation;

import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.moneyguard.auth.RateLimiter;

/**
 * How many messages that need the AI (text, voice notes, photos) one person may send a day.
 * The free AI plan is shared by everyone, so one busy person must not use it all up. Counts
 * reset at midnight in the person's own time zone. Zero or less means no limit.
 */
@Component
public class DailyAllowance {

	private final RateLimiter limiter;
	private final int perDay;

	DailyAllowance(RateLimiter limiter, @Value("${moneyguard.limits.messages-per-day:25}") int perDay) {
		this.limiter = limiter;
		this.perDay = perDay;
	}

	/** Counts one message; false once today's allowance is used up. */
	public boolean tryUse(UUID userId, LocalDate today) {
		// The date is in the key, so the count starts again at local midnight; the expiry only cleans up.
		return perDay <= 0 || limiter.tryUse("ai-day:" + userId + ":" + today, perDay, Duration.ofHours(26));
	}

	public int perDay() {
		return perDay;
	}
}
