package com.moneyguard.agents;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.moneyguard.agents.QuestionAgent.LlmQuestion;
import com.moneyguard.agents.SpendingQuestion.Kind;

/** The model's plan is checked before the database runs it. */
class QuestionAgentTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

	@Test
	void neverLooksIntoTheFuture() {
		var q = validate("TOTAL", "2026-12-01", "2026-12-31", null, null);
		assertThat(q.to()).isEqualTo(TODAY);
		assertThat(validate("TOTAL", "2027-01-01", "2027-01-31", null, null).kind()).isEqualTo(Kind.OTHER);
	}

	@Test
	void missingOrUnreadableDatesMeanEver() {
		assertThat(validate("LIST", null, null, null, null).from()).isEqualTo(SpendingQuestion.EVER);
		assertThat(validate("LIST", "last week", "today", null, null).from()).isEqualTo(SpendingQuestion.EVER);
	}

	@Test
	void anUnknownCategoryIsSearchedAsANameInsteadOfWideningTheAnswer() {
		var q = validate("TOTAL", null, null, "Biryani", null);
		assertThat(q.category()).isNull();
		assertThat(q.merchant()).isEqualTo("Biryani");
		assertThat(validate("TOTAL", null, null, "food", "Food")).satisfies(f -> {
			assertThat(f.category()).isEqualTo("Food");
			assertThat(f.merchant()).isNull();
		});
	}

	@Test
	void aShopIsNotNarrowedToACategoryTheUserDidNotName() {
		assertThat(validate("TOTAL", null, null, "Food", "Swiggy").category()).isNull();
		assertThat(validate("TOTAL", null, null, "Groceries", "DMart").category()).isEqualTo("Groceries");
	}

	@Test
	void aComparisonWithoutASecondPeriodUsesTheOneBefore() {
		var months = validate("COMPARE", "2026-12-01", "2026-12-20", null, null);
		assertThat(months.compareFrom()).isEqualTo("2026-11-01");
		assertThat(months.compareTo()).isEqualTo("2026-11-30");
		var weeks = validate("COMPARE", "2026-12-14", "2026-12-20", null, null);
		assertThat(weeks.compareFrom()).isEqualTo("2026-12-07");
		assertThat(weeks.compareTo()).isEqualTo("2026-12-13");
	}

	@Test
	void oddAnswersAreSafe() {
		assertThat(validate("DROP TABLE", null, null, null, null).kind()).isEqualTo(Kind.OTHER);
		assertThat(validate(null, null, null, null, null).kind()).isEqualTo(Kind.OTHER);
		var many = new LlmQuestion("LIST", null, null, null, null, null, "null", "cheque", 5000);
		var q = QuestionAgent.validate(many, "show everything", TODAY, List.of("Food"));
		assertThat(q.limit()).isEqualTo(QuestionAgent.MAX_ROWS);
		assertThat(q.merchant()).isNull();
		assertThat(q.paymentMode()).isNull();
	}

	private static SpendingQuestion validate(String kind, String from, String to, String category, String merchant) {
		return QuestionAgent.validate(new LlmQuestion(kind, from, to, null, null, category, merchant, null, null),
				"how much on groceries?", TODAY,
				List.of("Food", "Groceries"));
	}
}
