package com.moneyguard.friends;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.moneyguard.friends.SplitMath.Part;

class SplitMathTest {

	@Test
	void aBillIsSharedEquallyByTheUserAndTheirFriends() {
		var shares = SplitMath.divide(rs("1200"), true, null, parts("Rahul", "Priya", "Sam"), 0);

		assertThat(shares.mine()).isEqualByComparingTo("300");
		assertThat(shares.friends()).containsExactly(entry("Rahul", "300"), entry("Priya", "300"), entry("Sam", "300"));
	}

	@Test
	void paiseThatDoNotDivideGoOneByOneStartingWithTheUser() {
		var shares = SplitMath.divide(rs("100"), true, null, parts("Rahul", "Priya"), 0);

		assertThat(shares.mine()).isEqualByComparingTo("33.34");
		assertThat(shares.friends().values()).allSatisfy(v -> assertThat(v).isEqualByComparingTo("33.33"));
		assertThat(shares.mine().add(shares.friends().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)))
			.isEqualByComparingTo("100");
	}

	@Test
	void statedPartsAreKeptAndTheRestIsShared() {
		var shares = SplitMath.divide(rs("900"), true, rs("200"), List.of(new Part("Rahul", rs("400")),
				new Part("Priya", null)), 0);

		assertThat(shares.mine()).isEqualByComparingTo("200");
		assertThat(shares.friends()).containsExactly(entry("Rahul", "400"), entry("Priya", "300"));
	}

	@Test
	void aFriendWhoPaidForTheUserAloneGetsTheWholeAmount() {
		var shares = SplitMath.divide(rs("80"), true, null, List.of(), 0);

		assertThat(shares.mine()).isEqualByComparingTo("80");
		assertThat(shares.friends()).isEmpty();
	}

	@Test
	void theUserCanPayForOthersOnly() {
		var shares = SplitMath.divide(rs("500"), false, null, parts("Sam"), 0);

		assertThat(shares.mine()).isEqualByComparingTo("0");
		assertThat(shares.friends()).containsExactly(entry("Sam", "500"));
	}

	@Test
	void peopleWhoWereCountedButNotNamedGetAPartToo() {
		var shares = SplitMath.divide(rs("1200"), true, null, parts("Rahul"), 4);

		assertThat(shares.mine()).isEqualByComparingTo("300");
		assertThat(shares.unnamed()).isEqualTo(2);
		assertThat(shares.unnamedEach()).isEqualByComparingTo("300");
	}

	@Test
	void partsThatDoNotAddUpAreRefused() {
		assertThatThrownBy(() -> SplitMath.divide(rs("500"), true, rs("300"), List.of(new Part("Rahul", rs("300"))), 0))
			.isInstanceOf(SplitMath.DoesNotAddUp.class).hasMessageContaining("more than the bill");
		assertThatThrownBy(() -> SplitMath.divide(rs("500"), true, rs("100"), List.of(new Part("Rahul", rs("300"))), 0))
			.isInstanceOf(SplitMath.DoesNotAddUp.class).hasMessageContaining("don't add up");
		assertThatThrownBy(() -> SplitMath.divide(rs("500"), true, rs("200"), List.of(new Part("Rahul", rs("300")),
				new Part("Sam", null)), 0)).isInstanceOf(SplitMath.DoesNotAddUp.class).hasMessageContaining("nothing");
	}

	private static BigDecimal rs(String amount) {
		return new BigDecimal(amount).setScale(2);
	}

	private static List<Part> parts(String... friends) {
		return java.util.Arrays.stream(friends).map(f -> new Part(f, null)).toList();
	}

	private static java.util.Map.Entry<String, BigDecimal> entry(String name, String amount) {
		return java.util.Map.entry(name, rs(amount));
	}
}
