package com.moneyguard.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.agents.ExtractedExpense;
import com.moneyguard.agents.ReceiptAgent;
import com.moneyguard.agents.ReceiptAgent.Kind;
import com.moneyguard.agents.ReceiptAgent.Reading;
import com.moneyguard.ai.LlmException;
import com.moneyguard.messaging.MediaFile;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

/** Phase 4 exit check: at least 80% of receipts need no edit at all. */
@LiveTest
class ReceiptAccuracyLiveTest {

	/** The photos are dated shortly before this day. */
	private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

	@Autowired ReceiptAgent receipts;
	@Autowired UserRepository users;

	@Test
	void receiptsNeedNoEdit() throws Exception {
		UUID user = users.save(new User()).getId();
		List<String> problems = new ArrayList<>();
		int bills = 0;
		int rightBills = 0;
		for (String line : lines()) {
			String[] c = line.split("\t");
			Reading reading = read(user, c[0]);
			List<String> wrong = differences(c, reading);
			if (c[1].equals("EXPENSE")) {
				bills++;
				rightBills += wrong.isEmpty() ? 1 : 0;
			}
			else {
				assertThat(reading.kind()).as(c[0]).isNotEqualTo(Kind.EXPENSE);
			}
			if (!wrong.isEmpty()) {
				problems.add(c[0] + " " + wrong);
			}
		}
		System.out.println("RECEIPTS right " + rightBills + "/" + bills + ", problems: " + problems);
		assertThat(rightBills / (double) bills).as(problems.toString()).isGreaterThanOrEqualTo(0.8);
	}

	private static List<String> differences(String[] c, Reading reading) {
		if (!reading.kind().name().equals(c[1])) {
			return List.of("kind " + reading.kind());
		}
		List<String> wrong = new ArrayList<>();
		ExtractedExpense e = reading.expense();
		if (e == null) {
			return wrong;
		}
		if (e.amount() == null || e.amount().compareTo(new BigDecimal(c[2])) != 0) {
			wrong.add("amount " + e.amount());
		}
		if (e.merchant() == null || !Pattern.compile(c[3], Pattern.CASE_INSENSITIVE).matcher(e.merchant()).find()) {
			wrong.add("merchant " + e.merchant());
		}
		check(wrong, "date", c[4], e.date());
		check(wrong, "mode", c[5], e.paymentMode());
		check(wrong, "category", c[6], e.categoryHint());
		return wrong;
	}

	private static void check(List<String> wrong, String what, String expected, Object actual) {
		if (!expected.equals("-") && !expected.equals(String.valueOf(actual))) {
			wrong.add(what + " " + actual);
		}
	}

	/** The free plan allows 15 photos a minute, so a refusal is waited out. */
	private Reading read(UUID user, String file) throws Exception {
		for (int attempt = 1;; attempt++) {
			Instant start = Instant.now();
			try (InputStream in = getClass().getResourceAsStream("/eval/receipts/" + file)) {
				Reading reading = receipts.read(user, 1, new MediaFile(in.readAllBytes(), "image/jpeg"), null, TODAY);
				System.out.println("PHOTO " + file + " " + Duration.between(start, Instant.now()).toMillis() + " ms "
						+ reading);
				return reading;
			}
			catch (LlmException e) {
				if (attempt == 4) {
					throw e;
				}
				System.out.println("PHOTO " + file + " waiting: " + e.getMessage());
				Thread.sleep(Duration.ofSeconds(20));
			}
		}
	}

	private static List<String> lines() throws IOException {
		try (InputStream in = ReceiptAccuracyLiveTest.class.getResourceAsStream("/eval/receipts.tsv")) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.startsWith("#"))
				.toList();
		}
	}
}
