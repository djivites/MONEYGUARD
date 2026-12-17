package com.moneyguard.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
public class TestChannelConfiguration {

	@Bean
	@Primary
	RecordingChannel recordingChannel() {
		return new RecordingChannel();
	}
}
