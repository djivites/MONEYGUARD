package com.moneyguard.speech;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.moneyguard.messaging.MediaFile;

import tools.jackson.databind.json.JsonMapper;

class SarvamSpeechToTextTest {

	private static final String KEY = "secret-key";
	private static final String URL = "https://sarvam.test/speech-to-text";
	private static final MediaFile AUDIO = new MediaFile(new byte[] { 1, 2, 3 }, "audio/ogg");

	private MockRestServiceServer server;
	private SarvamSpeechToText speech;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		speech = client(builder, KEY);
	}

	@Test
	void sendsTheRecordingAndReadsTheTranscript() {
		server.expect(requestTo(URL))
			.andExpect(header("api-subscription-key", KEY))
			.andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
			.andExpect(content().string(Matchers.allOf(Matchers.containsString("saaras:v4"),
					Matchers.containsString("codemix"), Matchers.containsString("[\"Swiggy\","),
					Matchers.containsString("filename=\"voice.ogg\""))))
			.andRespond(withSuccess("""
					{"request_id": "r", "transcript": " कल 250 का lunch ", "language_code": "hi-IN"}""",
					MediaType.APPLICATION_JSON));

		var heard = speech.transcribe(AUDIO);

		assertThat(heard.text()).isEqualTo("कल 250 का lunch");
		assertThat(heard.language()).isEqualTo("hi-IN");
		server.verify();
	}

	@Test
	void anUnreadableRecordingIsNotAFailure() {
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST).body("bad audio"));
		assertThat(speech.transcribe(AUDIO).text()).isEmpty();
	}

	@Test
	void outagesAndQuotaCanBeRetriedAndNeverShowTheKey() {
		for (HttpStatus status : new HttpStatus[] { HttpStatus.TOO_MANY_REQUESTS, HttpStatus.FORBIDDEN,
				HttpStatus.SERVICE_UNAVAILABLE }) {
			server.reset();
			server.expect(requestTo(URL)).andRespond(withStatus(status));
			assertThatThrownBy(() -> speech.transcribe(AUDIO)).isInstanceOf(SpeechException.class)
				.hasMessageContaining(String.valueOf(status.value()))
				.hasMessageNotContaining(KEY);
		}
	}

	@Test
	void withoutAKeyNothingIsSent() {
		SarvamSpeechToText unset = client(RestClient.builder(), " ");
		assertThatThrownBy(() -> unset.transcribe(AUDIO)).hasMessageContaining("SARVAM_API_KEY");
	}

	@Test
	void keyTermsStayWithinSarvamsLimit() {
		assertThat(SarvamSpeechToText.KEY_TERMS).hasSizeLessThanOrEqualTo(50).doesNotHaveDuplicates();
	}

	private static SarvamSpeechToText client(RestClient.Builder builder, String key) {
		return new SarvamSpeechToText(builder, new SpeechProperties(key, "https://sarvam.test", "saaras:v4"),
				JsonMapper.builder().build());
	}
}
