package com.moneyguard.ai;

/**
 * The LLM behind an interface (PRD section 11), so providers and model sizes can be swapped.
 * Implementations must receive PII-masked text only.
 */
public interface LlmProvider {

	/** Free-form completion, for replies and summaries. */
	String complete(String systemPrompt, String userPrompt);

	/**
	 * Structured output: the model's JSON is parsed into {@code type}. Callers still validate
	 * the result before trusting it.
	 */
	<T> T completeStructured(String systemPrompt, String userPrompt, Class<T> type);
}
