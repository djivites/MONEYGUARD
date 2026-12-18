package com.moneyguard.testsupport;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import com.moneyguard.ai.LlmException;
import com.moneyguard.ai.LlmProvider;

/**
 * A scriptable LLM for tests: answers each structured call with what the test registered for
 * that result type, and records every prompt it was sent.
 */
public class FakeLlm implements LlmProvider {

	public record Call(String system, String user, Class<?> type) {
	}

	public final List<Call> calls = new CopyOnWriteArrayList<>();
	private final Map<Class<?>, Function<String, ?>> answers = new ConcurrentHashMap<>();

	public <T> void answer(Class<T> type, Function<String, T> answer) {
		answers.put(type, answer);
	}

	public <T> void answer(Class<T> type, T fixed) {
		answers.put(type, prompt -> fixed);
	}

	public void reset() {
		calls.clear();
		answers.clear();
	}

	@Override
	public String complete(String systemPrompt, String userPrompt) {
		calls.add(new Call(systemPrompt, userPrompt, String.class));
		return "ok";
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T> T completeStructured(String systemPrompt, String userPrompt, Class<T> type) {
		calls.add(new Call(systemPrompt, userPrompt, type));
		Function<String, ?> answer = answers.get(type);
		if (answer == null) {
			throw new LlmException("FakeLlm has no answer for " + type.getSimpleName());
		}
		return (T) answer.apply(userPrompt);
	}
}
