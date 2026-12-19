package com.moneyguard.ai;

import java.util.Map;
import java.util.Optional;

import com.moneyguard.messaging.MediaFile;

/** Reads facts from a photo. Gemini does this, as Groq offers no vision model on our account. */
public interface VisionReader {

	/**
	 * @param instructions what to look for
	 * @param request      the user's part, such as a caption; personal details are masked
	 * @param schema       the JSON to answer with, as an OpenAPI schema
	 * @return the answer, which callers still validate; empty when the photo cannot be read
	 * @throws LlmException when the service failed and a later try may work
	 */
	<T> Optional<T> read(MediaFile photo, String instructions, String request, Map<String, Object> schema,
			Class<T> type);
}
