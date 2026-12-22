package com.moneyguard.conversation;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Keeps a message about friends that MoneyGuard was unsure of, so a reply such as "I paid" or
 * "Rahul paid" can be read together with it.
 */
public interface SplitFollowUp {

	Duration TTL = Duration.ofMinutes(10);

	/** Messages longer than this are not kept; nobody answers a question with an essay. */
	int MAX_LENGTH = 1000;

	void remember(UUID userId, String text);

	/** Whether a message is kept, without forgetting it. */
	boolean waiting(UUID userId);

	/** The kept message, which is then forgotten. */
	Optional<String> take(UUID userId);
}
