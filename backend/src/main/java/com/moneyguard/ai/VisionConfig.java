package com.moneyguard.ai;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import tools.jackson.databind.json.JsonMapper;

@Configuration
class VisionConfig {

	@Bean
	VisionReader visionReader(RestClient.Builder builder, VisionProperties properties, PiiMasker masker,
			JsonMapper json) {
		var factory = new JdkClientHttpRequestFactory(
				HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
		factory.setReadTimeout(Duration.ofSeconds(30));
		return new GeminiVisionReader(builder.clone().requestFactory(factory), properties, masker, json);
	}
}
