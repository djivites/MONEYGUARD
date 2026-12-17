package com.moneyguard.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.agents.ExtractedExpense;
import com.moneyguard.agents.ExtractionAgent;
import com.moneyguard.transactions.PaymentMode;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

@LiveTest
class ExtractionLiveTest {

	private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

	@Autowired ExtractionAgent agent;
	@Autowired UserRepository users;

	@Test
	void realModelSplitsAndResolvesDates() {
		UUID user = users.save(new User()).getId();

		List<ExtractedExpense> two = agent.extract(user, 1, "auto 80, tea 20", IST);
		System.out.println("auto 80, tea 20 -> " + two);
		assertThat(two).extracting(e -> e.amount().intValue()).containsExactlyInAnyOrder(80, 20);

		List<ExtractedExpense> upi = agent.extract(user, 2, "kal 250 ka lunch kiya swiggy se upi", IST);
		System.out.println("kal 250 ka lunch... -> " + upi);
		assertThat(upi).hasSize(1);
		assertThat(upi.getFirst().amount().intValue()).isEqualTo(250);
		assertThat(upi.getFirst().date()).isEqualTo(LocalDate.now(IST).minusDays(1));
		assertThat(upi.getFirst().paymentMode()).isEqualTo(PaymentMode.UPI);
	}
}
