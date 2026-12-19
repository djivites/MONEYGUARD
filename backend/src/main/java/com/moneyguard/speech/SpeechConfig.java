package com.moneyguard.speech;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

@Configuration
class SpeechConfig {

	@Bean
	SpeechToText speechToText(RestClient.Builder builder, SpeechProperties properties, JsonMapper json) {
		// Transcribing takes under two seconds; give up early enough to still retry.
		var factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
		factory.setReadTimeout(Duration.ofSeconds(15));
		return new SarvamSpeechToText(builder.clone().requestFactory(factory), properties, json);
	}
}
