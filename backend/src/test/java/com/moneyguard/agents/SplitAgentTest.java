package com.moneyguard.agents;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.moneyguard.agents.SplitAgent.Bill;
import com.moneyguard.agents.SplitAgent.LlmSplit;
import com.moneyguard.agents.SplitAgent.LlmSplit.Part;
import com.moneyguard.agents.SplitAgent.Settle;
import com.moneyguard.agents.SplitAgent.Unclear;
import com.moneyguard.friends.SplitMath;

/** The checks on what the model read; the model itself is not called. */
class SplitAgentTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 22);
	private static final List<String> CATEGORIES = List.of("Food", "Eating out", "Transport");

	@Test
	void aSplitBillKeepsEachFriendOnceAndTheirStatedParts() {
		var answer = shared(900.0, "me", List.of("Rahul", "me", "Priya"), List.of(new Part("rahul", 700.0)), 200.0);

		Bill bill = (Bill) SplitAgent.check(answer, "dinner 900, my part 200, rahul 700, priya", TODAY, CATEGORIES);

		assertThat(bill.paidBy()).isNull();
		assertThat(bill.friends()).extracting(p -> p.friend() + "=" + p.exact())
			.containsExactly("Rahul=700.00", "Priya=null");
		assertThat(bill.myPart()).isEqualByComparingTo("200");
		assertThat(bill.categoryHint()).isEqualTo("Eating out");
		assertThat(bill.confidence()).isEqualTo(0.95);
	}

	@Test
	void anAmountThatIsNotInTheMessageLowersConfidence() {
		Bill bill = (Bill) SplitAgent.check(shared(1300.0, "me", List.of("Rahul"), List.of(), null),
				"lunch 1200 split with Rahul", TODAY, CATEGORIES);

		assertThat(bill.confidence()).isLessThan(0.8);
		assertThat(bill.issues()).contains("amount not found in message");
	}

	@Test
	void aPartTheModelWorkedOutItselfIsLeftToTheMaths() {
		var answer = shared(900.0, "me", List.of("Rahul", "Priya"),
				List.of(new Part("Rahul", 400.0), new Part("Priya", 300.0)), 200.0);

		Bill bill = (Bill) SplitAgent.check(answer, "dinner 900, my part 200, Rahul 400, Priya the rest", TODAY,
				CATEGORIES);

		assertThat(bill.friends()).extracting(p -> p.friend() + "=" + p.exact())
			.containsExactly("Rahul=400.00", "Priya=null");
		assertThat(bill.confidence()).isEqualTo(0.95);
	}

	@Test
	void aFriendWhoPaidIsKeptAsThePayer() {
		Bill bill = (Bill) SplitAgent.check(shared(80.0, "Rahul", List.of(), List.of(), null), "Rahul paid auto 80 for me", TODAY,
				CATEGORIES);

		assertThat(bill.paidBy()).isEqualTo("Rahul");
		assertThat(bill.meIncluded()).isTrue();
	}

	@Test
	void aBillWithNobodyElseIsNotASplit() {
		assertThat(SplitAgent.check(shared(250.0, "me", List.of(), List.of(), null), "lunch 250 split", TODAY, CATEGORIES))
			.isInstanceOf(Unclear.class);
	}

	@Test
	void wordsForTheUserAreNeverFriends() {
		assertThat(SplitAgent.name("me")).isNull();
		assertThat(SplitAgent.name("Mujhe")).isNull();
		assertThat(SplitAgent.name("everyone")).isNull();
		assertThat(SplitAgent.name("12345")).isNull();
		assertThat(SplitAgent.name("  priya  ")).isEqualTo("Priya");
		assertThat(SplitAgent.name("राहुल")).isEqualTo("राहुल");
	}

	@Test
	void payingBackKnowsWhoPaidWhom() {
		var answer = new LlmSplit("SETTLE", 200.0, null, null, null, null, "Priya", null, null, null, null, null, "Priya", 0.9);

		Settle settle = (Settle) SplitAgent.check(answer, "Priya gave me back 200", TODAY, CATEGORIES);

		assertThat(settle.friend()).isEqualTo("Priya");
		assertThat(settle.byMe()).isFalse();
		assertThat(settle.amount()).isEqualByComparingTo("200");
	}

	@Test
	void aTappedAnswerDecidesWhoPaidWhateverTheModelSaid() {
		var confused = new LlmSplit("SHARED", 60.0, "cab", null, null, null, "me", List.of("kevin"), List.of(), false,
				null, null, null, 0.4);

		Bill theyPaid = (Bill) SplitAgent.check(SplitAgent.shape(confused, SplitAgent.Answered.THEY_PAID,
				List.of("Kevin")), "i paid 60 for cab to kevin", TODAY, CATEGORIES);
		assertThat(theyPaid.paidBy()).isEqualTo("Kevin");
		assertThat(theyPaid.meIncluded()).isTrue();
		assertThat(theyPaid.friends()).isEmpty();
		assertThat(theyPaid.confidence()).isEqualTo(0.9);

		Bill shared = (Bill) SplitAgent.check(SplitAgent.shape(confused, SplitAgent.Answered.SHARED, List.of("Kevin")),
				"i paid 60 for cab to kevin", TODAY, CATEGORIES);
		assertThat(shared.paidBy()).isNull();
		assertThat(shared.friends()).extracting(SplitMath.Part::friend).containsExactly("Kevin");

		Settle back = (Settle) SplitAgent.check(SplitAgent.shape(confused, SplitAgent.Answered.PAID_BACK,
				List.of()), "i paid 60 for cab to kevin", TODAY, CATEGORIES);
		assertThat(back.friend()).isEqualTo("Kevin");
		assertThat(back.byMe()).isTrue();
	}

	@Test
	void notAboutFriendsIsSaidSo() {
		var answer = new LlmSplit("OTHER", 300.0, "lunch", null, null, null, null, null, null, null, null, null, null, 0.9);

		assertThat(((Unclear) SplitAgent.check(answer, "lunch with Rahul 300", TODAY, CATEGORIES)).notAboutFriends())
			.isTrue();
	}

	private static LlmSplit shared(Double amount, String paidBy, List<String> people, List<Part> parts, Double myPart) {
		return new LlmSplit("SHARED", amount, "dinner", null, null, "eating out", paidBy, people, parts, true, myPart, null, null,
				0.95);
	}
}
