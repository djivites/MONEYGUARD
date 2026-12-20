package com.moneyguard.insights;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import com.moneyguard.agents.SpendingQuestion;

/** Remembers a user's last question, so "and last month?" makes sense. Holds no amounts. */
public interface QuestionMemory {

	Duration TTL = Duration.ofMinutes(30);

	void remember(UUID userId, SpendingQuestion question);

	Optional<SpendingQuestion> last(UUID userId);
}
