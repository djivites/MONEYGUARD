package com.moneyguard.speech;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Speech-to-text settings ({@code moneyguard.speech.*}). */
@ConfigurationProperties("moneyguard.speech")
public record SpeechProperties(String sarvamApiKey, @DefaultValue("https://api.sarvam.ai") String baseUrl,
		@DefaultValue("saaras:v4") String model) {
}
