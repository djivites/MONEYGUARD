package com.moneyguard.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.agents.SplitAgent;
import com.moneyguard.agents.SplitAgent.Balances;
import com.moneyguard.agents.SplitAgent.Bill;
import com.moneyguard.agents.SplitAgent.Settle;
import com.moneyguard.friends.SplitMath;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

/**
 * The real model reads the examples the bot gives. Seven Groq requests. A fake model once hid
 * that friends without a stated part came back as an empty list.
 */
@LiveTest
class SplitLiveTest {

	private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

	@Autowired SplitAgent agent;
	@Autowired UserRepository users;

	@Test
	void theBotsOwnExamplesAreUnderstood() {
		UUID user = users.save(new User()).getId();

		Bill lunch = (Bill) agent.read(user, 1, "lunch 1200 split with Rahul, Priya and Sam", ZONE);
		assertThat(lunch.paidBy()).isNull();
		assertThat(lunch.total()).isEqualByComparingTo("1200");
		assertThat(lunch.friends()).extracting(p -> p.friend() + "=" + p.exact())
			.containsExactly("Rahul=null", "Priya=null", "Sam=null");

		Bill dinner = (Bill) agent.read(user, 2, "dinner 900, my part 200, Rahul 400, Priya the rest", ZONE);
		assertThat(dinner.myPart()).isEqualByComparingTo("200");
		assertThat(dinner.friends()).extracting(p -> p.friend() + "=" + p.exact())
			.containsExactly("Rahul=400.00", "Priya=null");

		Bill auto = (Bill) agent.read(user, 3, "Rahul paid auto 80 for me", ZONE);
		assertThat(auto.paidBy()).isEqualTo("Rahul");
		assertThat(auto.total()).isEqualByComparingTo("80");

		Bill cab = (Bill) agent.read(user, 6, "kevin paid 30 for cab", ZONE);
		assertThat(cab.paidBy()).isEqualTo("Kevin");
		assertThat(cab.meIncluded()).isTrue();

		assertThat(((SplitAgent.Unclear) agent.read(user, 7, "lunch with Rahul 300", ZONE)).notAboutFriends()).isTrue();

		Settle back = (Settle) agent.read(user, 4, "paid Rahul 300", ZONE);
		assertThat(back.friend()).isEqualTo("Rahul");
		assertThat(back.byMe()).isTrue();

		assertThat(agent.read(user, 5, "who owes me?", ZONE)).isInstanceOf(Balances.class);
	}

	/** Three Groq requests: what the buttons under "How was Kevin part of this?" add to the message. */
	@Test
	void theAnswerToHowAFriendWasPartOfItIsUnderstood() {
		UUID user = users.save(new User()).getId();
		String text = "i paid 60 for cab to kevin";

		var read = agent.read(user, 1,
				text + "\n(I paid the whole bill and it was shared equally between me and Kevin)", ZONE);
		assertThat(read).isInstanceOf(Bill.class);
		Bill shared = (Bill) read;
		assertThat(shared.paidBy()).isNull();
		assertThat(shared.friends()).extracting(SplitMath.Part::friend).containsExactly("Kevin");

		var paid = agent.read(user, 2, text + "\n(Kevin paid the whole amount, and it was all my own expense)", ZONE);
		assertThat(paid).isInstanceOf(Bill.class);
		Bill theyPaid = (Bill) paid;
		assertThat(theyPaid.paidBy()).isEqualTo("Kevin");

		var settled = agent.read(user, 3,
				text + "\n(I paid Kevin back; this settles up, it is not a new bill)", ZONE);
		assertThat(settled).isInstanceOf(Settle.class);
		Settle back = (Settle) settled;
		assertThat(back.friend()).isEqualTo("Kevin");
		assertThat(back.byMe()).isTrue();
		assertThat(back.amount()).isEqualByComparingTo("60");
	}
}
