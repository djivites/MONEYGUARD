package com.moneyguard.live;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.ai.LlmProvider;

@LiveTest
class GroqLiveTest {

	@Autowired LlmProvider llm;

	record Parsed(int amount, String item) {
	}

	@Test
	void returnsStructuredOutput() {
		Parsed parsed = llm.completeStructured(
				"Extract the expense from the message.", "spent 250 on lunch", Parsed.class);

		assertThat(parsed.amount()).isEqualTo(250);
		assertThat(parsed.item()).containsIgnoringCase("lunch");
	}
}
