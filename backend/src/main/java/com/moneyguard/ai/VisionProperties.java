package com.moneyguard.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Photo reading settings ({@code moneyguard.vision.*}). */
@ConfigurationProperties("moneyguard.vision")
public record VisionProperties(String geminiApiKey,
		@DefaultValue("https://generativelanguage.googleapis.com/v1beta") String baseUrl,
		@DefaultValue("gemini-3.5-flash-lite") String model) {
}
