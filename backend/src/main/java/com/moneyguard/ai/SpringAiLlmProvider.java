package com.moneyguard.ai;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

/**
 * {@link LlmProvider} backed by Spring AI. The model behind it is set in application.yml
 * (Groq through its OpenAI-compatible API), so changing provider is a configuration change.
 */
@Component
public class SpringAiLlmProvider implements LlmProvider {

	private final ChatClient chat;

	public SpringAiLlmProvider(ChatClient.Builder builder) {
		this.chat = builder.build();
	}

	@Override
	public String complete(String systemPrompt, String userPrompt) {
		return chat.prompt().system(systemPrompt).user(userPrompt).call().content();
	}

	@Override
	public <T> T completeStructured(String systemPrompt, String userPrompt, Class<T> type) {
		T result = chat.prompt().system(systemPrompt).user(userPrompt).call().entity(type);
		if (result == null) {
			throw new LlmException("The model returned no usable " + type.getSimpleName());
		}
		return result;
	}
}
