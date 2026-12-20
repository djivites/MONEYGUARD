package com.moneyguard.insights;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.moneyguard.agents.QuestionAgent;
import com.moneyguard.agents.SpendingQuestion;

/** Question in, answer out: the AI understands it, the database answers it (FR-11). */
@Component
public class SpendingChat {

	private final QuestionAgent agent;
	private final QuestionMemory memory;
	private final SpendingAnswers answers;

	SpendingChat(QuestionAgent agent, QuestionMemory memory, SpendingAnswers answers) {
		this.agent = agent;
		this.memory = memory;
		this.answers = answers;
	}

	public String answer(UUID userId, long messageId, String text, LocalDate today) {
		SpendingQuestion question = agent.understand(userId, messageId, text, memory.last(userId).orElse(null), today);
		if (question.kind() != SpendingQuestion.Kind.OTHER) {
			memory.remember(userId, question);
		}
		return answers.answer(userId, question, today);
	}
}
