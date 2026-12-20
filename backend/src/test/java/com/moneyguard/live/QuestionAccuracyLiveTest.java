package com.moneyguard.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.agents.QuestionAgent;
import com.moneyguard.agents.SpendingQuestion;
import com.moneyguard.agents.SpendingQuestion.Kind;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

/** Are questions understood? Uses one Groq request per question, plus two for follow-ups. */
@LiveTest
class QuestionAccuracyLiveTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

	@Autowired QuestionAgent agent;
	@Autowired UserRepository users;

	@Test
	void questionsAreUnderstood() throws Exception {
		UUID user = users.save(new User()).getId();
		List<String> lines;
		try (InputStream in = getClass().getResourceAsStream("/eval/questions.tsv")) {
			lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.startsWith("#")).toList();
		}
		List<String> wrong = new ArrayList<>();
		for (String line : lines) {
			String[] c = line.split("\t", 2);
			String got = describe(ask(user, c[0], null));
			if (!got.equals(c[1])) {
				wrong.add(c[0] + " -> " + got + " but wanted " + c[1]);
			}
		}

		SpendingQuestion first = new SpendingQuestion(Kind.TOTAL, LocalDate.of(2026, 12, 1), TODAY, null, null, "Food",
				null, null, 5);
		check(wrong, ask(user, "and last month?", first), "TOTAL\t2026-11-01\t2026-11-30\tFood\t-\t-\t-");
		check(wrong, ask(user, "how much on petrol this week?", first), "TOTAL\t2026-12-14\t2026-12-20\tFuel\t-\t-\t-");

		int all = lines.size() + 2;
		System.out.println("QUESTIONS right " + (all - wrong.size()) + "/" + all);
		wrong.forEach(w -> System.out.println("QUESTIONS wrong: " + w));
		assertThat(wrong).hasSizeLessThanOrEqualTo(all / 10);
	}

	private static void check(List<String> wrong, SpendingQuestion q, String expected) {
		if (!describe(q).equals(expected)) {
			wrong.add("follow-up -> " + describe(q) + " but wanted " + expected);
		}
	}

	private static String describe(SpendingQuestion q) {
		if (q.kind() == Kind.OTHER) {
			return "OTHER\t-\t-\t-\t-\t-\t-";
		}
		return String.join("\t", q.kind().name(), q.from().toString(), q.to().toString(), dash(q.category()),
				dash(q.merchant()), dash(q.paymentMode()),
				q.compareFrom() == null ? "-" : q.compareFrom() + " " + q.compareTo());
	}

	private static String dash(Object value) {
		return value == null ? "-" : value.toString();
	}

	/** The free plan limits tokens per minute, so a refusal is waited out. */
	private SpendingQuestion ask(UUID user, String text, SpendingQuestion previous) throws InterruptedException {
		for (int attempt = 1;; attempt++) {
			try {
				return agent.understand(user, 1, text, previous, TODAY);
			}
			catch (RuntimeException e) {
				if (attempt == 4) {
					throw e;
				}
				System.out.println("QUESTIONS waiting after " + e.getClass().getSimpleName());
				Thread.sleep(Duration.ofSeconds(20));
			}
		}
	}
}
