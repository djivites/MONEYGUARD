package com.moneyguard.speech;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.moneyguard.messaging.MediaFile;

import tools.jackson.databind.json.JsonMapper;

/**
 * Sarvam's speech-to-text (https://docs.sarvam.ai). "codemix" keeps English words in English
 * letters and Hindi in Devanagari, and writes spoken numbers as digits ("dhai sau" becomes 250).
 */
public class SarvamSpeechToText implements SpeechToText {

	/** Names to listen for, so "Blinkit" does not become "blinkets". Sarvam accepts up to 50. */
	static final List<String> KEY_TERMS = List.of("Swiggy", "Zomato", "Blinkit", "Zepto", "Instamart", "BigBasket",
			"DMart", "Amazon", "Flipkart", "Myntra", "Uber", "Ola", "Rapido", "IRCTC", "IndiGo", "Jio", "Airtel",
			"Netflix", "Spotify", "Hotstar", "BookMyShow", "Apollo", "PharmEasy", "UPI", "GPay", "PhonePe", "Paytm",
			"auto", "metro", "petrol", "recharge", "chai");

	private static final Logger log = LoggerFactory.getLogger(SarvamSpeechToText.class);

	private final RestClient rest;
	private final SpeechProperties properties;
	private final String keyTerms;

	SarvamSpeechToText(RestClient.Builder builder, SpeechProperties properties, JsonMapper json) {
		this.rest = builder.build();
		this.properties = properties;
		this.keyTerms = json.writeValueAsString(KEY_TERMS);
		if (!hasKey()) {
			log.warn("SARVAM_API_KEY is not set: voice notes will not work");
		}
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record Answer(String transcript, @JsonProperty("language_code") String language) {
	}

	@Override
	public Transcript transcribe(MediaFile audio) {
		if (!hasKey()) {
			throw new SpeechException("SARVAM_API_KEY is not set");
		}
		MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
		form.add("model", properties.model());
		form.add("mode", "codemix");
		form.add("language_code", "unknown");
		form.add("keyterms", keyTerms);
		form.add("file", filePart(audio));
		try {
			Answer answer = rest.post()
				.uri(properties.baseUrl() + "/speech-to-text")
				.header("api-subscription-key", properties.sarvamApiKey())
				.contentType(MediaType.MULTIPART_FORM_DATA)
				.body(form)
				.retrieve()
				.body(Answer.class);
			String text = answer == null || answer.transcript() == null ? "" : answer.transcript().trim();
			return new Transcript(text, answer == null ? null : answer.language());
		}
		catch (RestClientResponseException e) {
			int status = e.getStatusCode().value();
			if (status == 400 || status == 422) {
				// This recording cannot be read, and trying again would not change that.
				log.warn("Sarvam refused a recording ({}): {}", status, shortened(e.getResponseBodyAsString()));
				return new Transcript("", null);
			}
			throw new SpeechException("Sarvam answered " + status);
		}
		catch (RestClientException e) {
			throw new SpeechException("Sarvam could not be reached: " + e.getClass().getSimpleName());
		}
	}

	private static HttpEntity<ByteArrayResource> filePart(MediaFile audio) {
		String extension = switch (audio.mimeType()) {
			case "audio/mpeg" -> "mp3";
			case "audio/mp4" -> "m4a";
			case "audio/webm" -> "webm"; // recorded in a web browser
			case "audio/wav", "audio/x-wav" -> "wav";
			default -> "ogg";
		};
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.parseMediaType(audio.mimeType()));
		return new HttpEntity<>(new ByteArrayResource(audio.bytes()) {
			@Override
			public String getFilename() {
				return "voice." + extension;
			}
		}, headers);
	}

	private boolean hasKey() {
		return properties.sarvamApiKey() != null && !properties.sarvamApiKey().isBlank();
	}

	private static String shortened(String text) {
		return text.length() <= 200 ? text : text.substring(0, 200);
	}
}
