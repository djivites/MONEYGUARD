package com.moneyguard.testsupport;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;

/** Test doubles for the outside world: chat channel, LLM and Redis-backed drafts. */
@TestConfiguration(proxyBeanMethods = false)
public class TestChannelConfiguration {

	/** Not primary: replies still pass through the routing channel, which sends the website's to its chat. */
	@Bean
	@Order(Ordered.HIGHEST_PRECEDENCE)
	RecordingChannel recordingChannel() {
		return new RecordingChannel();
	}

	@Bean
	@Primary
	InMemoryPendingExpenseStore inMemoryPendingExpenseStore() {
		return new InMemoryPendingExpenseStore();
	}

	@Bean
	@Primary
	InMemorySplitFollowUp inMemorySplitFollowUp() {
		return new InMemorySplitFollowUp();
	}

	@Bean
	@Primary
	InMemoryQuestionMemory inMemoryQuestionMemory() {
		return new InMemoryQuestionMemory();
	}

	@Bean
	@Primary
	InMemoryAuthStores inMemoryAuthStores() {
		return new InMemoryAuthStores();
	}

	@Bean
	@Primary
	InMemoryWebChatScratch inMemoryWebChatScratch() {
		return new InMemoryWebChatScratch();
	}

	@Bean
	@Primary
	FakeSpeech fakeSpeech() {
		return new FakeSpeech();
	}

	@Bean
	@Primary
	FakeVision fakeVision() {
		return new FakeVision();
	}

	/** Integration tests never call the real LLM: this replaces it everywhere. */
	@Bean
	@Primary
	FakeLlm fakeLlm() {
		return new FakeLlm();
	}
}
