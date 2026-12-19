package com.moneyguard.speech;

/** The speech service could not be used. Messages never contain the API key or the transcript. */
public class SpeechException extends RuntimeException {

	public SpeechException(String message) {
		super(message);
	}
}
