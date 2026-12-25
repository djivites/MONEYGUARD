package com.moneyguard.ai;

import java.util.Locale;

/**
 * An AI provider refused a request because a free daily allowance is used up (HTTP 429 with a
 * "per day" limit). Retrying today cannot help, so the message is answered and not retried.
 * A per-minute 429 is not this: it stays an ordinary {@link LlmException} and is retried later.
 */
public class AiLimitReached extends LlmException {

	public AiLimitReached(String provider) {
		super(provider + " daily limit reached");
	}

	/** True when {@code error} or one of its causes is a provider's "used up for today" answer. */
	public static boolean isDaily(Throwable error) {
		for (Throwable t = error; t != null; t = t.getCause()) {
			if (t instanceof AiLimitReached) {
				return true;
			}
			String text = (t.getClass().getName() + " " + t.getMessage()).toLowerCase(Locale.ROOT);
			boolean tooMany = text.contains("429") || text.contains("ratelimit") || text.contains("rate limit")
					|| text.contains("resource_exhausted");
			if (tooMany && (text.contains("per day") || text.contains("perday") || text.contains("daily"))) {
				return true;
			}
			if (t.getCause() == t) {
				break;
			}
		}
		return false;
	}
}
