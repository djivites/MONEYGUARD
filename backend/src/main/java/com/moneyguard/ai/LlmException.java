package com.moneyguard.ai;

/** The LLM call failed or returned something that could not be used. */
public class LlmException extends RuntimeException {

	public LlmException(String message) {
		super(message);
	}

	public LlmException(String message, Throwable cause) {
		super(message, cause);
	}
}
