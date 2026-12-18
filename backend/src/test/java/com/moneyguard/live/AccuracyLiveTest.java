package com.moneyguard.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.agents.CategorizerAgent;
import com.moneyguard.agents.ExtractedExpense;
import com.moneyguard.agents.ExtractionAgent;
import com.moneyguard.agents.Intent;
import com.moneyguard.agents.Route;
import com.moneyguard.agents.RouterAgent;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

/**
 * Phase 1 exit check: runs the labeled messages in {@code eval/expense-messages.tsv} through the
 * real router, extraction and categorizer, and requires at least 90% of them fully right.
 * A message counts as right only if the intent, every amount, every category and any date or
 * payment-mode check all match. The report is written to target/accuracy-report.txt.
 */
@LiveTest
class AccuracyLiveTest {

	private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
	private static final double REQUIRED = 0.90;

	@Autowired RouterAgent router;
	@Autowired ExtractionAgent extraction;
	@Autowired CategorizerAgent categorizer;
	@Autowired UserRepository users;

	record Case(String text, List<BigDecimal> amounts, List<List<String>> expected, Map<String, String> checks) {
		boolean isExpense() {
			return !amounts.isEmpty();
		}
	}

	@Test
	void atLeastNinetyPercentOfLabeledMessagesAreFullyRight() throws IOException {
		Files.deleteIfExists(Path.of("target", "accuracy-report.txt")); // never show an old run's result
		UUID user = users.save(new User()).getId();
		List<Case> cases = load();
		List<String> failures = new ArrayList<>();
		int right = 0;
		int amountsRight = 0;
		int expenseCases = 0;

		for (int i = 0; i < cases.size(); i++) {
			Case c = cases.get(i);
			long messageId = 10_000 + i;
			Route route = router.route(user, messageId, c.text());
			String problem;
			if (!c.isExpense()) {
				problem = c.expected().getFirst().contains(route.intent().name()) ? null
						: "intent " + route.intent() + ", expected " + c.expected().getFirst();
			}
			else {
				expenseCases++;
				if (route.intent() != Intent.EXPENSE) {
					problem = "intent " + route.intent() + ", expected EXPENSE";
				}
				else {
					List<ExtractedExpense> found = extraction.extract(user, messageId, c.text(), IST);
					problem = checkAmounts(c, found);
					if (problem == null) {
						amountsRight++;
						problem = checkDetails(user, messageId, c, found);
					}
				}
			}
			if (problem == null) {
				right++;
			}
			else {
				failures.add("✗ " + c.text() + " -> " + problem);
			}
		}

		double accuracy = (double) right / cases.size();
		String report = String.format("Fully right: %d/%d (%.1f%%)%nAmounts right: %d/%d expense messages%n%n%s%n",
				right, cases.size(), accuracy * 100, amountsRight, expenseCases, String.join("\n", failures));
		Files.writeString(Path.of("target", "accuracy-report.txt"), report);
		System.out.println(report);
		assertThat(accuracy).as(report).isGreaterThanOrEqualTo(REQUIRED);
	}

	private static String checkAmounts(Case c, List<ExtractedExpense> found) {
		List<BigDecimal> got = found.stream()
			.map(e -> e.amount() == null ? null : e.amount().stripTrailingZeros())
			.sorted((a, b) -> a == null ? -1 : b == null ? 1 : a.compareTo(b))
			.toList();
		List<BigDecimal> want = c.amounts().stream().map(BigDecimal::stripTrailingZeros).sorted().toList();
		return got.equals(want) ? null : "amounts " + got + ", expected " + want;
	}

	private String checkDetails(UUID user, long messageId, Case c, List<ExtractedExpense> found) {
		List<String> problems = new ArrayList<>();
		for (ExtractedExpense e : found) {
			int index = indexOf(c.amounts(), e.amount());
			String category = categorizer.categorize(user, messageId, e.merchant(), e.categoryHint()).category().getName();
			if (!c.expected().get(index).contains(category)) {
				problems.add(e.merchant() + " as " + category + ", expected " + c.expected().get(index));
			}
		}
		ExtractedExpense first = found.getFirst();
		String date = c.checks().get("date");
		if (date != null && !LocalDate.now(IST).plusDays(Long.parseLong(date)).equals(first.date())) {
			problems.add("date " + first.date() + ", expected today" + date);
		}
		String mode = c.checks().get("mode");
		if (mode != null && (first.paymentMode() == null || !mode.equals(first.paymentMode().name()))) {
			problems.add("mode " + first.paymentMode() + ", expected " + mode);
		}
		return problems.isEmpty() ? null : String.join("; ", problems);
	}

	private static int indexOf(List<BigDecimal> amounts, BigDecimal amount) {
		for (int i = 0; i < amounts.size(); i++) {
			if (amounts.get(i).compareTo(amount) == 0) {
				return i;
			}
		}
		throw new IllegalStateException("amount " + amount + " was checked already");
	}

	private static List<Case> load() throws IOException {
		try (InputStream in = AccuracyLiveTest.class.getResourceAsStream("/eval/expense-messages.tsv")) {
			String all = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			List<Case> cases = new ArrayList<>();
			for (String line : all.split("\\R")) {
				if (line.isBlank() || line.startsWith("#")) {
					continue;
				}
				String[] cols = line.split("\t");
				List<BigDecimal> amounts = cols[1].equals("-") ? List.of()
						: Arrays.stream(cols[1].split(";")).map(BigDecimal::new).toList();
				List<List<String>> expected = Arrays.stream(cols[2].split(";"))
					.map(alternatives -> List.of(alternatives.split("\\|")))
					.toList();
				Map<String, String> checks = new HashMap<>();
				if (cols.length > 3) {
					for (String check : cols[3].split(",")) {
						String[] kv = check.split("=");
						checks.put(kv[0], kv[1]);
					}
				}
				cases.add(new Case(cols[0], amounts, expected, checks));
			}
			return cases;
		}
	}
}
