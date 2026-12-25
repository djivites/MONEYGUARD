package com.moneyguard.ai;

import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.moneyguard.messaging.MediaFile;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Google's Gemini API (https://ai.google.dev/api/generate-content), answering in fixed JSON. */
class GeminiVisionReader implements VisionReader {

	/** Far above any Telegram photo; only huge images sent as files are larger. */
	static final int MAX_BYTES = 10 * 1024 * 1024;

	private static final Logger log = LoggerFactory.getLogger(GeminiVisionReader.class);

	private final RestClient rest;
	private final VisionProperties properties;
	private final PiiMasker masker;
	private final JsonMapper json;

	GeminiVisionReader(RestClient.Builder builder, VisionProperties properties, PiiMasker masker, JsonMapper json) {
		this.rest = builder.build();
		this.properties = properties;
		this.masker = masker;
		this.json = json;
		if (!hasKey()) {
			log.warn("GEMINI_API_KEY is not set: receipt photos will not work");
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record Answer(List<Candidate> candidates) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record Candidate(Content content) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record Content(List<Part> parts) {
	}

	/** @param thought true for the model's notes to itself, which are not part of the answer */
	@JsonIgnoreProperties(ignoreUnknown = true)
	record Part(String text, Boolean thought) {
	}

	@Override
	public <T> Optional<T> read(MediaFile photo, String instructions, String request, Map<String, Object> schema,
			Class<T> type) {
		if (!hasKey()) {
			throw new LlmException("GEMINI_API_KEY is not set");
		}
		if (!photo.mimeType().startsWith("image/") || photo.bytes().length > MAX_BYTES) {
			return Optional.empty();
		}
		Map<String, Object> body = Map.of(
				"systemInstruction", Map.of("parts", List.of(Map.of("text", instructions))),
				"contents", List.of(Map.of("role", "user", "parts", List.of(
						Map.of("inlineData", Map.of("mimeType", photo.mimeType(),
								"data", Base64.getEncoder().encodeToString(photo.bytes()))),
						Map.of("text", masker.mask(request))))),
				"generationConfig", Map.of("responseMimeType", "application/json", "responseSchema", schema));
		String text = textOf(call(body));
		if (text.isBlank()) {
			return Optional.empty(); // unreadable, or refused by the provider's safety filter
		}
		try {
			return Optional.ofNullable(json.readValue(text, type));
		}
		catch (JacksonException e) {
			throw new LlmException("Gemini's answer was not the expected JSON"); // it may hold receipt details
		}
	}

	private Answer call(Map<String, Object> body) {
		try {
			return rest.post()
				.uri(properties.baseUrl() + "/models/{model}:generateContent", properties.model())
				.header("x-goog-api-key", properties.geminiApiKey())
				.contentType(MediaType.APPLICATION_JSON)
				.body(body)
				.retrieve()
				.body(Answer.class);
		}
		catch (RestClientResponseException e) {
			int status = e.getStatusCode().value();
			// A bad key is also a 400, so only a complaint about the image means "unreadable".
			if (status == 400 && e.getResponseBodyAsString().toLowerCase(Locale.ROOT).contains("image")) {
				log.warn("Gemini could not read a photo");
				return null;
			}
			if (status == 429 && e.getResponseBodyAsString().toLowerCase(Locale.ROOT).contains("perday")) {
				throw new AiLimitReached("Gemini"); // the free plan's photos for today are used up
			}
			throw new LlmException("Gemini answered " + status);
		}
		catch (RestClientException e) {
			throw new LlmException("Gemini could not be reached: " + e.getClass().getSimpleName());
		}
	}

	private static String textOf(Answer answer) {
		if (answer == null || answer.candidates() == null || answer.candidates().isEmpty()) {
			return "";
		}
		Content content = answer.candidates().getFirst().content();
		if (content == null || content.parts() == null) {
			return "";
		}
		return content.parts().stream()
			.filter(p -> p.text() != null && !Boolean.TRUE.equals(p.thought()))
			.map(Part::text).collect(Collectors.joining());
	}

	private boolean hasKey() {
		return properties.geminiApiKey() != null && !properties.geminiApiKey().isBlank();
	}
}
