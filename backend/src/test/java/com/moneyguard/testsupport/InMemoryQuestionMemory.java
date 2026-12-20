package com.moneyguard.testsupport;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.moneyguard.agents.SpendingQuestion;
import com.moneyguard.insights.QuestionMemory;

/** Remembers questions for tests, so they do not need a Redis server. */
public class InMemoryQuestionMemory implements QuestionMemory {

	private final Map<UUID, SpendingQuestion> questions = new ConcurrentHashMap<>();

	@Override
	public void remember(UUID userId, SpendingQuestion question) {
		questions.put(userId, question);
	}

	@Override
	public Optional<SpendingQuestion> last(UUID userId) {
		return Optional.ofNullable(questions.get(userId));
	}
}
