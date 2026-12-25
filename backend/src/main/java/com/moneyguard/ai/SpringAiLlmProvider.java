package com.moneyguard.ai;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/**
 * {@link LlmProvider} backed by Spring AI. The model behind it is set in application.yml
 * (Groq through its OpenAI-compatible API), so changing provider is a configuration change.
 * User text is always PII-masked before it is sent.
 */
@Component
public class SpringAiLlmProvider implements LlmProvider {

	private final ChatClient chat;
	private final PiiMasker masker;

	public SpringAiLlmProvider(ChatClient.Builder builder, PiiMasker masker) {
		this.chat = builder.build();
		this.masker = masker;
	}

	@Override
	public String complete(String systemPrompt, String userPrompt) {
		try {
			return chat.prompt().system(systemPrompt).user(masker.mask(userPrompt)).call().content();
		}
		catch (RuntimeException e) {
			throw dailyLimitOr(e);
		}
	}

	@Override
	public <T> T completeStructured(String systemPrompt, String userPrompt, Class<T> type) {
		T result;
		try {
			result = chat.prompt().system(systemPrompt).user(masker.mask(userPrompt)).call().entity(type);
		}
		catch (RuntimeException e) {
			throw dailyLimitOr(e);
		}
		if (result == null) {
			throw new LlmException("The model returned no usable " + type.getSimpleName());
		}
		return result;
	}

	/** Groq's free plan has a daily allowance; once it is used up, say so instead of retrying. */
	private static RuntimeException dailyLimitOr(RuntimeException e) {
		return AiLimitReached.isDaily(e) ? new AiLimitReached("Groq") : e;
	}
}
