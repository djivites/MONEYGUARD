package com.moneyguard.testsupport;

import com.moneyguard.messaging.MediaFile;
import com.moneyguard.speech.SpeechException;
import com.moneyguard.speech.SpeechToText;

/** "Hears" whatever the test sets; null stands for a service that is down. */
public class FakeSpeech implements SpeechToText {

	public String hears = "";
	public int calls;

	@Override
	public Transcript transcribe(MediaFile audio) {
		calls++;
		if (hears == null) {
			throw new SpeechException("down");
		}
		return new Transcript(hears, "hi-IN");
	}
}
