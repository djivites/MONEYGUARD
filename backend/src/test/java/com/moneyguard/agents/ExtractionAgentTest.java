package com.moneyguard.agents;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.moneyguard.agents.ExtractionAgent.LlmResult;
import com.moneyguard.agents.ExtractionAgent.LlmResult.Item;
import com.moneyguard.audit.AuditService;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.transactions.PaymentMode;

class ExtractionAgentTest {

	private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
	private static final LocalDate TODAY = LocalDate.now(IST);
	private static final List<String> CATEGORIES = List.of("Eating out", "Cab and auto", "Tea and snacks", "Food");

	private final FakeLlm llm = new FakeLlm();
	private final CategoryRepository categories = mock(CategoryRepository.class);
	private final ExtractionAgent agent = new ExtractionAgent(llm, mock(AuditService.class), categories);

	@Test
	void splitsSeveralExpensesAndPassesTodayAndCategoriesToTheModel() {
		when(categories.findAllByOrderByIdAsc()).thenReturn(List.of());
		llm.answer(LlmResult.class, new LlmResult(List.of(
				new Item(80.0, "INR", "auto", null, "CASH", "Cab and auto", 0.95),
				new Item(20.0, null, "tea", null, null, "Tea and snacks", 0.9))));

		List<ExtractedExpense> out = agent.extract(UUID.randomUUID(), 1, "auto 80, tea 20 cash", IST);

		assertThat(out).hasSize(2);
		assertThat(out.get(0).amount()).isEqualByComparingTo("80");
		assertThat(out.get(0).paymentMode()).isEqualTo(PaymentMode.CASH);
		assertThat(out.get(1).currency()).isEqualTo("INR");
		assertThat(out.get(1).date()).isEqualTo(TODAY);
		assertThat(llm.calls.getFirst().system()).contains(TODAY.toString());
	}

	@Test
	void categoriesAreShownGroupedUnderTheirParent() {
		Category food = new Category("Food", null);
		Category transport = new Category("Transport", null);
		List<Category> all = List.of(food, transport, new Category("Other", null), new Category("Eating out", food),
				new Category("Tea and snacks", food), new Category("Fuel", transport));

		assertThat(ExtractionAgent.categoryTree(all)).isEqualTo("""
				Food: Eating out, Tea and snacks
				Transport: Fuel
				Other""");
	}

	@Test
	void inventedAmountLowersConfidence() {
		var out = validate("spent 250 on lunch", new Item(520.0, "INR", "lunch", null, null, "Eating out", 0.95));

		assertThat(out.confidence()).isLessThanOrEqualTo(0.5);
		assertThat(out.issues()).contains("amount not found in message");
	}

	@Test
	void missingOrInvalidAmountMeansAsk() {
		assertThat(validate("lunch at cafe", new Item(null, null, "cafe", null, null, null, 0.9)).confidence())
			.isLessThanOrEqualTo(0.3);
		var negative = validate("refund -50", new Item(-50.0, null, "refund", null, null, null, 0.9));
		assertThat(negative.amount()).isNull();
		assertThat(negative.issues()).contains("amount out of range");
	}

	@Test
	void futureDatesBecomeTodayAndAreFlagged() {
		var out = validate("tea 20", new Item(20.0, null, "tea", TODAY.plusDays(3).toString(), null, null, 0.9));

		assertThat(out.date()).isEqualTo(TODAY);
		assertThat(out.issues()).contains("future date");
	}

	@Test
	void unknownCategoriesAndPaymentModesAreDropped() {
		var out = validate("tea 20", new Item(20.0, "rs", "tea", "yesterday", "bitcoin", "Snacky stuff", 0.9));

		assertThat(out.categoryHint()).isNull();
		assertThat(out.paymentMode()).isNull();
		assertThat(out.currency()).isEqualTo("INR");
		assertThat(out.issues()).contains("unreadable date", "unknown currency");
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"spent 250 on lunch          | 250    | true",
			"rent 15,000 paid            | 15000  | true",
			"swiggy 349.50               | 349.50 | true",
			"1.5k on shoes               | 1500   | true",
			"do sau ka petrol            | 200    | true",
			"spent 250 on lunch          | 25     | false"
	})
	void amountCheck(String text, BigDecimal amount, boolean expected) {
		assertThat(ExtractionAgent.amountAppearsIn(amount, text.strip())).isEqualTo(expected);
	}

	private static ExtractedExpense validate(String text, Item item) {
		return ExtractionAgent.validate(new LlmResult(List.of(item)), text, TODAY, CATEGORIES).getFirst();
	}
}
