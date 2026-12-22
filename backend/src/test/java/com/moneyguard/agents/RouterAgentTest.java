package com.moneyguard.agents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.moneyguard.audit.AuditService;
import com.moneyguard.testsupport.FakeLlm;

class RouterAgentTest {

	private final FakeLlm llm = new FakeLlm();
	private final AuditService audit = mock(AuditService.class);
	private final RouterAgent router = new RouterAgent(llm, audit);

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"spent 250 on lunch                   | EXPENSE",
			"auto 80, tea 20                      | EXPENSE",
			"Swiggy 349 upi                       | EXPENSE",
			"how much did I spend on food?        | QUESTION",
			"biggest expenses last week           | QUESTION",
			"food budget 5000                     | BUDGET",
			"am I within my budget?               | BUDGET",
			"खाने का बजट 5000                      | BUDGET",
			"kitna kharcha hua is mahine          | QUESTION",
			"no it was 300                        | CORRECTION",
			"actually that was groceries          | CORRECTION",
			"that was 300 not 250                 | CORRECTION",
			"make it 300 instead of 250           | CORRECTION",
			"300 nahi 250 tha                     | CORRECTION",
			"300 नहीं 250 था                       | CORRECTION",
			"नहीं, वो 300 था                       | CORRECTION",
			"इस महीने कितना खर्च हुआ                | QUESTION",
			"क्या मैंने खाने पर खर्च किया             | QUESTION",
			"कल 250 का lunch किया Swiggy से        | EXPENSE",
			"lunch 200 not dinner                 | EXPENSE",
			"lunch 1200 split with Rahul and Priya | SPLIT",
			"Rahul paid auto 80 for me            | SPLIT",
			"Rahul ne 200 diye lunch ke           | SPLIT",
			"rahul paid 80 for auto               | SPLIT",
			"how much do I owe Rahul?             | SPLIT",
			"who owes me?                         | SPLIT",
			"settled with Sam                     | SPLIT",
			"Priya gave me back 200               | SPLIT",
			"dinner 900 split 3 ways              | SPLIT",
			"mere liye Rahul ne 80 diye           | SPLIT",
			"I paid 250 for lunch                 | EXPENSE",
			"lunch with mom 300                   | EXPENSE",
			"hi                                   | GREETING",
			"Thanks!                              | GREETING"
	})
	void clearCasesNeedNoAi(String text, Intent expected) {
		Route route = RouterAgent.byRules(text.strip());
		assertThat(route).isNotNull();
		assertThat(route.intent()).isEqualTo(expected);
		assertThat(route.decidedBy()).isEqualTo("rule");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"/start           | help",
			"help             | help",
			"undo             | undo",
			"Login            | login",
			"/login           | login",
			"dashboard        | login",
			"Delete my data   | delete_data",
			"delete my data!  | delete_data"
	})
	void commands(String text, String command) {
		Route route = RouterAgent.byRules(text.strip());
		assertThat(route.intent()).isEqualTo(Intent.COMMAND);
		assertThat(route.command()).isEqualTo(command);
	}

	@Test
	void namingAKnownFriendIsAboutFriends() {
		assertThat(RouterAgent.byRules("paid Rahul 300", List.of("Rahul Sharma")).intent()).isEqualTo(Intent.SPLIT);
		assertThat(RouterAgent.byRules("paid Rahul 300", List.of()).intent()).isEqualTo(Intent.EXPENSE);
		assertThat(RouterAgent.byRules("paid swiggy 300", List.of("Rahul")).intent()).isEqualTo(Intent.EXPENSE);
	}

	@Test
	void unclearTextAsksTheLlmAndIsAudited() {
		llm.answer(RouterAgent.LlmDecision.class, new RouterAgent.LlmDecision("expense", 0.82));
		UUID user = UUID.randomUUID();

		Route route = router.route(user, 5, "do sau ka petrol");

		assertThat(route.intent()).isEqualTo(Intent.EXPENSE);
		assertThat(route.decidedBy()).isEqualTo("llm");
		assertThat(route.confidence()).isEqualTo(0.82);
		assertThat(llm.calls).hasSize(1);
		verify(audit).record(eq(user), eq("router"), eq("message:5"), any(Route.class), anyDouble());
	}

	@Test
	void llmCannotInventCommandsOrUnknownIntents() {
		llm.answer(RouterAgent.LlmDecision.class, new RouterAgent.LlmDecision("COMMAND", 0.9));
		assertThat(router.route(UUID.randomUUID(), 1, "wipe everything please").intent()).isEqualTo(Intent.OTHER);

		llm.answer(RouterAgent.LlmDecision.class, new RouterAgent.LlmDecision("banana", 0.9));
		assertThat(router.route(UUID.randomUUID(), 2, "lunch at the cafe").intent()).isEqualTo(Intent.OTHER);
	}
}
