package com.moneyguard.speech;

import com.moneyguard.messaging.MediaFile;

/** Turns a voice note into text. Sarvam was chosen by testing on Hindi, English and Hinglish. */
public interface SpeechToText {

	/** The longest voice note that can be transcribed. */
	int MAX_SECONDS = 30;

	/**
	 * @return the transcript; its text is empty when nothing could be understood
	 * @throws SpeechException when the service failed and a later try may work
	 */
	Transcript transcribe(MediaFile audio);

	/** @param language detected language such as "hi-IN", may be null */
	record Transcript(String text, String language) {
	}
}
