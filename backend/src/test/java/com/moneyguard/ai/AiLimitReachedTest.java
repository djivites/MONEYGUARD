package com.moneyguard.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AiLimitReachedTest {

	@Test
	void groqsRequestsPerDayAnswerIsTheDailyLimit() {
		var groq = new RuntimeException("429: Rate limit reached for model `openai/gpt-oss-120b` in organization "
				+ "`org_x` service tier `on_demand` on requests per day (RPD): Limit 100, Used 100, Requested 1.");
		assertThat(AiLimitReached.isDaily(new IllegalStateException("wrapped", groq))).isTrue();
	}

	@Test
	void aPerMinuteLimitOrAnotherErrorIsNot() {
		assertThat(AiLimitReached.isDaily(new RuntimeException(
				"429: Rate limit reached ... on tokens per minute (TPM): Limit 8000"))).isFalse();
		assertThat(AiLimitReached.isDaily(new RuntimeException("500: server error, try again per day"))).isFalse();
		assertThat(AiLimitReached.isDaily(new RuntimeException((String) null))).isFalse();
	}
}
