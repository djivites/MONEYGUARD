package com.moneyguard.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.moneyguard.messaging.MediaFile;

import tools.jackson.databind.json.JsonMapper;

class GeminiVisionReaderTest {

	private static final String KEY = "secret-key";
	private static final String URL = "https://gemini.test/models/some-model:generateContent";
	private static final MediaFile PHOTO = new MediaFile(new byte[] { 1, 2, 3 }, "image/jpeg");

	record Total(Double amount) {
	}

	private MockRestServiceServer server;
	private GeminiVisionReader vision;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		vision = reader(builder, KEY);
	}

	@Test
	void sendsThePhotoWithAMaskedCaptionAndReadsTheJson() {
		server.expect(requestTo(URL))
			.andExpect(header("x-goog-api-key", KEY))
			.andExpect(content().json("""
					{"systemInstruction": {"parts": [{"text": "find the total"}]},
					 "contents": [{"role": "user", "parts": [
					   {"inlineData": {"mimeType": "image/jpeg", "data": "AQID"}},
					   {"text": "lunch with [phone]"}]}],
					 "generationConfig": {"responseMimeType": "application/json", "responseSchema": {"type": "OBJECT"}}}"""))
			.andRespond(withSuccess("""
					{"candidates": [{"content": {"parts": [{"text": "hmm", "thought": true},
					  {"text": "{\\"amount\\": 250.5}"}]}, "finishReason": "STOP"}], "usageMetadata": {}}""",
					MediaType.APPLICATION_JSON));

		assertThat(read("lunch with 9876543210", PHOTO)).contains(new Total(250.5));
		server.verify();
	}

	@Test
	void anUnreadableOrRefusedPhotoIsEmpty() {
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
			.body("{\"error\":{\"message\":\"Unable to process input image.\"}}"));
		server.expect(requestTo(URL)).andRespond(withSuccess("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}",
				MediaType.APPLICATION_JSON));
		assertThat(read("x", PHOTO)).isEmpty();
		assertThat(read("x", PHOTO)).isEmpty();
	}

	@Test
	void otherFilesAreNotSent() {
		assertThat(read("x", new MediaFile(new byte[1], "application/octet-stream"))).isEmpty();
		assertThat(read("x", new MediaFile(new byte[GeminiVisionReader.MAX_BYTES + 1], "image/png"))).isEmpty();
	}

	@Test
	void theFreePlansUsedUpPhotosForTodayAreTheDailyLimit() {
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("""
				{"error": {"code": 429, "status": "RESOURCE_EXHAUSTED", "details": [{"violations": [
				  {"quotaId": "GenerateRequestsPerDayPerProjectPerModel-FreeTier"}]}]}}"""));
		assertThatThrownBy(() -> read("x", PHOTO)).isInstanceOf(AiLimitReached.class);
	}

	@Test
	void failuresCanBeRetriedAndNeverShowTheKeyOrTheAnswer() {
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
			.body("{\"error\":{\"message\":\"API key not valid\"}}"));
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		server.expect(requestTo(URL)).andRespond(withSuccess(
				"{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"private words\"}]}}]}",
				MediaType.APPLICATION_JSON));
		for (String reason : new String[] { "400", "429", "not the expected JSON" }) {
			assertThatThrownBy(() -> read("x", PHOTO)).isInstanceOf(LlmException.class)
				.hasMessageContaining(reason)
				.hasMessageNotContaining(KEY)
				.hasMessageNotContaining("private");
		}
	}

	@Test
	void withoutAKeyNothingIsSent() {
		GeminiVisionReader unset = reader(RestClient.builder(), "");
		assertThatThrownBy(() -> unset.read(PHOTO, "i", "r", Map.of(), Total.class))
			.hasMessageContaining("GEMINI_API_KEY");
	}

	private Optional<Total> read(String request, MediaFile photo) {
		return vision.read(photo, "find the total", request, Map.of("type", "OBJECT"), Total.class);
	}

	private static GeminiVisionReader reader(RestClient.Builder builder, String key) {
		return new GeminiVisionReader(builder, new VisionProperties(key, "https://gemini.test", "some-model"),
				new PiiMasker(), JsonMapper.builder().build());
	}
}
