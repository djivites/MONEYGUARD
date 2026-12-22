package com.moneyguard.testsupport;

import java.util.Map;
import java.util.Optional;

import com.moneyguard.ai.LlmException;
import com.moneyguard.ai.VisionReader;
import com.moneyguard.messaging.MediaFile;

/** "Sees" whatever the test sets; null stands for an unreadable photo. */
public class FakeVision implements VisionReader {

	public Object sees;
	public boolean down;
	public String request;
	public MediaFile photo;

	@Override
	public <T> Optional<T> read(MediaFile photo, String instructions, String request, Map<String, Object> schema,
			Class<T> type) {
		this.request = request;
		this.photo = photo;
		if (down) {
			throw new LlmException("down");
		}
		return Optional.ofNullable(type.cast(sees));
	}
}
