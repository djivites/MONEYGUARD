package com.moneyguard.agents;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.IntegrationTest;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

@IntegrationTest
class CategorizerAgentIntegrationTest {

	@Autowired CategorizerAgent categorizer;
	@Autowired CategoryRepository categories;
	@Autowired UserRepository users;

	private UUID user;

	@BeforeEach
	void newUser() {
		user = users.save(new User()).getId();
	}

	@Test
	void merchantRulesComeBeforeTheModelsGuess() {
		var result = categorizer.categorize(user, 1, "Uber Auto", "Travel");

		assertThat(result.category().getName()).isEqualTo("Cab and auto");
		assertThat(result.source()).isEqualTo("rule");
	}

	@Test
	void higherPriorityRuleWins() {
		assertThat(categorizer.categorize(user, 1, "Swiggy Instamart", null).category().getName())
			.isEqualTo("Groceries");
		assertThat(categorizer.categorize(user, 1, "Swiggy", null).category().getName())
			.isEqualTo("Food delivery");
	}

	@Test
	void rulesMatchWholeWordsOnly() {
		// "ola" must not match "Coca Cola"; the model's hint is used instead.
		var result = categorizer.categorize(user, 1, "Coca Cola", "Tea and snacks");

		assertThat(result.category().getName()).isEqualTo("Tea and snacks");
		assertThat(result.source()).isEqualTo("llm");
	}

	@Test
	void unknownMerchantWithoutHintFallsBackToOther() {
		var result = categorizer.categorize(user, 1, "Sharma ji", null);

		assertThat(result.category().getName()).isEqualTo("Other");
		assertThat(result.source()).isEqualTo("default");
	}

	@Test
	void learnsTheUsersCorrectionForThatUserOnly() {
		var groceries = categories.findByNameIgnoreCase("Groceries").orElseThrow();
		categorizer.learn(user, "  SWIGGY ", groceries);

		var mine = categorizer.categorize(user, 1, "swiggy", null);
		assertThat(mine.category().getName()).isEqualTo("Groceries");
		assertThat(mine.source()).isEqualTo("override");

		UUID someoneElse = users.save(new User()).getId();
		assertThat(categorizer.categorize(someoneElse, 1, "Swiggy", null).category().getName())
			.isEqualTo("Food delivery");
	}

	@Test
	void learningAgainReplacesThePreviousChoice() {
		categorizer.learn(user, "chaayos", categories.findByNameIgnoreCase("Eating out").orElseThrow());
		categorizer.learn(user, "Chaayos", categories.findByNameIgnoreCase("Tea and snacks").orElseThrow());

		assertThat(categorizer.categorize(user, 1, "chaayos", null).category().getName())
			.isEqualTo("Tea and snacks");
	}
}
