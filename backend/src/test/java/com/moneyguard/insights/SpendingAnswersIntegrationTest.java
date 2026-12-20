package com.moneyguard.insights;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.SpendingQuestion;
import com.moneyguard.agents.SpendingQuestion.Kind;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.common.Money;
import com.moneyguard.transactions.ExpenseService;
import com.moneyguard.transactions.ExpenseService.NewExpense;
import com.moneyguard.transactions.PaymentMode;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

/**
 * Phase 5 exit check: answers match the totals. Random expenses are added up a second time here, in
 * plain Java, and must equal what the bot says.
 */
@IntegrationTest
class SpendingAnswersIntegrationTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);
	private static final LocalDate DEC = LocalDate.of(2026, 12, 1);
	private static final LocalDate NOV = LocalDate.of(2026, 11, 1);
	private static final LocalDate NOV_END = LocalDate.of(2026, 11, 30);

	private record Entry(BigDecimal amount, String shop, Category category, PaymentMode mode, LocalDate date) {
	}

	@Autowired SpendingAnswers answers;
	@Autowired ExpenseService expenses;
	@Autowired CategoryRepository categories;
	@Autowired UserRepository users;

	private UUID user;
	private final List<Entry> mine = new ArrayList<>();

	@BeforeEach
	void twoUsersWithRandomExpenses() {
		user = users.save(new User()).getId();
		UUID other = users.save(new User()).getId();
		Random random = new Random(42);
		List<Category> all = categories.findAllByOrderByIdAsc();
		String[] shops = { "Swiggy", "swiggy", "Team lunch", "tea", "DMart", "100% Juice", "Domino's Pizza" };
		PaymentMode[] modes = { PaymentMode.UPI, PaymentMode.CASH, PaymentMode.CARD, null };
		for (int i = 0; i < 200; i++) {
			Entry e = new Entry(BigDecimal.valueOf(random.nextInt(100, 500_000), 2), shops[random.nextInt(shops.length)],
					random.nextInt(10) == 0 ? null : all.get(random.nextInt(all.size())), modes[random.nextInt(4)],
					TODAY.minusDays(random.nextInt(70)));
			boolean toMe = i % 4 != 0;
			expenses.record(toMe ? user : other,
					new NewExpense(e.amount(), "INR", e.shop(), e.date(), e.mode(), 1), e.category(), null);
			if (toMe) {
				mine.add(e);
			}
		}
	}

	@Test
	void totalsMatchForEveryCategoryPeriodAndPaymentMode() {
		for (Category c : categories.findAllByOrderByIdAsc()) {
			checkTotal(DEC, TODAY, c.getName(), null, null, e -> isIn(e.category(), c));
			checkTotal(NOV, NOV_END, c.getName(), null, null, e -> isIn(e.category(), c));
		}
		for (PaymentMode mode : List.of(PaymentMode.UPI, PaymentMode.CASH, PaymentMode.CARD)) {
			checkTotal(NOV, TODAY, null, null, mode, e -> e.mode() == mode);
		}
		checkTotal(SpendingQuestion.EVER, TODAY, null, null, null, e -> true);
		checkTotal(TODAY.minusDays(1), TODAY, null, null, null, e -> true);
	}

	@Test
	void shopNamesMatchWholeWordsInAnyCase() {
		checkTotal(NOV, TODAY, null, "SWIGGY", null, e -> e.shop().equalsIgnoreCase("swiggy"));
		checkTotal(NOV, TODAY, null, "tea", null, e -> e.shop().equals("tea"));
		checkTotal(NOV, TODAY, null, "domino", null, e -> e.shop().startsWith("Domino"));
		checkTotal(NOV, TODAY, null, "100%", null, e -> e.shop().startsWith("100%"));
		assertThat(ask(Kind.TOTAL, NOV, TODAY, null, "%", null)).startsWith("No expenses");
	}

	@Test
	void theSplitByCategoryAddsUp() {
		String answer = ask(Kind.BY_CATEGORY, DEC, TODAY, null, null, null);
		List<Entry> december = in(DEC, TODAY);
		assertThat(answer).startsWith("You spent " + Money.format(sum(december), "INR") + " this month (1–20 Dec):");
		Map<String, List<Entry>> byTop = december.stream().collect(Collectors.groupingBy(e -> top(e.category())));
		byTop.forEach((name, list) -> assertThat(answer).contains("• " + name + ": " + Money.format(sum(list), "INR")));
		assertThat(answer.lines().count()).isEqualTo(byTop.size() + 1L);
	}

	@Test
	void topShopsAndBiggestExpensesAreInOrder() {
		Map<String, BigDecimal> byShop = in(NOV, TODAY).stream().collect(Collectors.groupingBy(
				e -> e.shop().toLowerCase(), Collectors.reducing(BigDecimal.ZERO, Entry::amount, BigDecimal::add)));
		List<String> expected = byShop.values().stream().sorted(Comparator.reverseOrder()).limit(3)
			.map(v -> Money.format(v, "INR")).toList();
		assertThat(amountsIn(ask(Kind.TOP_SHOPS, NOV, TODAY, null, null, null), 3)).isEqualTo(expected);

		List<String> biggest = in(NOV, TODAY).stream().map(Entry::amount).sorted(Comparator.reverseOrder()).limit(3)
			.map(v -> Money.format(v, "INR")).toList();
		assertThat(amountsIn(ask(Kind.BIGGEST, NOV, TODAY, null, null, null), 3)).isEqualTo(biggest);
	}

	@Test
	void comparisonsAndAveragesMatch() {
		BigDecimal now = sum(in(DEC, TODAY));
		BigDecimal before = sum(in(NOV, NOV_END));
		String compared = answers.answer(user,
				new SpendingQuestion(Kind.COMPARE, DEC, TODAY, NOV, NOV_END, null, null, null, 5), TODAY);
		assertThat(compared).startsWith(Money.format(now.subtract(before).abs(), "INR"))
			.contains(now.compareTo(before) > 0 ? " more (" : " less (")
			.contains("this month (1–20 Dec): " + Money.format(now, "INR"))
			.contains("in November 2026: " + Money.format(before, "INR"));

		assertThat(ask(Kind.DAILY_AVERAGE, DEC, TODAY, null, null, null))
			.startsWith("About " + Money.format(now.divide(BigDecimal.valueOf(20), 0, RoundingMode.HALF_UP), "INR"))
			.endsWith(" over 20 days.");
	}

	@Test
	void otherCurrenciesAreNeverMixedIn() {
		expenses.record(user, new NewExpense(new BigDecimal("12.50"), "USD", "Hotel", TODAY, null, 1), null, null);
		assertThat(ask(Kind.TOTAL, DEC, TODAY, null, null, null))
			.startsWith("You spent " + Money.format(sum(in(DEC, TODAY)), "INR"))
			.endsWith("Plus USD 12.50, not included above.");
	}

	private void checkTotal(LocalDate from, LocalDate to, String category, String shop, PaymentMode mode,
			Predicate<Entry> matches) {
		List<Entry> expected = in(from, to).stream().filter(matches).toList();
		String answer = ask(Kind.TOTAL, from, to, category, shop, mode);
		if (expected.isEmpty()) {
			assertThat(answer).startsWith("No expenses");
		}
		else {
			assertThat(answer).startsWith("You spent " + Money.format(sum(expected), "INR") + " ")
				.contains(", in " + expected.size() + " expense");
		}
	}

	private String ask(Kind kind, LocalDate from, LocalDate to, String category, String shop, PaymentMode mode) {
		return answers.answer(user,
				new SpendingQuestion(kind, from, to, null, null, category, shop, mode, kind == Kind.LIST ? 5 : 3), TODAY);
	}

	private static List<String> amountsIn(String answer, int rows) {
		return answer.lines().skip(1).limit(rows)
			.map(line -> line.substring(line.lastIndexOf('₹')).replaceAll(" \\(.*", "")).toList();
	}

	private List<Entry> in(LocalDate from, LocalDate to) {
		return mine.stream().filter(e -> !e.date().isBefore(from) && !e.date().isAfter(to)).toList();
	}

	private static BigDecimal sum(List<Entry> list) {
		return list.stream().map(Entry::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	private static boolean isIn(Category category, Category wanted) {
		return category != null && (category.getName().equals(wanted.getName())
				|| category.getParent() != null && category.getParent().getName().equals(wanted.getName()));
	}

	private static String top(Category category) {
		return category == null ? "No category"
				: category.getParent() == null ? category.getName() : category.getParent().getName();
	}
}
