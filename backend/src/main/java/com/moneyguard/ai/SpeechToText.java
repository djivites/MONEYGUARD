package com.moneyguard.ai;

/** Voice-note transcription (Phase 3). Provider is chosen after testing on Hindi and Hinglish. */
public interface SpeechToText {

	/**
	 * @param languageHint BCP-47 code such as "hi-IN", or null to auto-detect
	 */
	Transcript transcribe(byte[] audio, String mimeType, String languageHint);

	record Transcript(String text, String language, double confidence) {
	}
}
