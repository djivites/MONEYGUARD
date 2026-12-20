package com.moneyguard.dashboard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.CategorizerAgent;
import com.moneyguard.auth.SessionCookie;
import com.moneyguard.auth.SessionTokens;
import com.moneyguard.budgets.BudgetService;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.transactions.Transaction;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

import jakarta.servlet.http.Cookie;

/** The dashboard's API as the website calls it. */
@IntegrationTest
@AutoConfigureMockMvc
class DashboardApiIntegrationTest {

	private static final LocalDate TODAY = LocalDate.now(ZoneId.of("Asia/Kolkata"));

	@Autowired MockMvc mvc;
	@Autowired UserRepository users;
	@Autowired TransactionRepository transactions;
	@Autowired CategoryRepository categories;
	@Autowired CategorizerAgent categorizer;
	@Autowired SessionTokens tokens;
	@Autowired BudgetService budgets;

	private User me;
	private User stranger;

	@BeforeEach
	void setUp() {
		me = users.save(new User());
		stranger = users.save(new User());
	}

	@Test
	void summaryAddsUpTheMonthByTopLevelCategory() throws Exception {
		save(me, "100.50", "Cafe", "Eating out", LocalDate.of(2026, 3, 1));
		save(me, "200", "DMart", "Groceries", LocalDate.of(2026, 3, 31));
		save(me, "50", "Lunch", "Food", LocalDate.of(2026, 3, 10));
		save(me, "400", "Uber", "Cab and auto", LocalDate.of(2026, 3, 10));
		save(me, "70", "Misc", null, LocalDate.of(2026, 3, 10));
		save(me, "900", "Uber", "Cab and auto", LocalDate.of(2026, 2, 28));
		save(me, "30", "Tea", "Tea and snacks", LocalDate.of(2025, 10, 1));
		save(me, "5000", "Too old", "Other", LocalDate.of(2025, 9, 30));
		save(me, "5000", "Next month", "Other", LocalDate.of(2026, 4, 1));
		Transaction dollars = save(me, "12", "Hosting", "Subscriptions", LocalDate.of(2026, 3, 5));
		dollars.setCurrency("USD");
		transactions.save(dollars);
		save(stranger, "7777", "Not mine", "Food", LocalDate.of(2026, 3, 10));

		call(get("/api/summary?month=2026-03")).andExpect(status().isOk())
			.andExpect(jsonPath("$.month").value("2026-03"))
			.andExpect(jsonPath("$.total").value(820.5))
			.andExpect(jsonPath("$.count").value(5))
			.andExpect(jsonPath("$.previousTotal").value(900.0))
			.andExpect(jsonPath("$.previousThrough").value("2026-02-28"))
			.andExpect(jsonPath("$.categories[*].name").value(contains("Transport", "Food", null)))
			.andExpect(jsonPath("$.categories[1].total").value(350.5))
			.andExpect(jsonPath("$.categories[1].count").value(3))
			.andExpect(jsonPath("$.trend[*].month").value(
					contains("2025-10", "2025-11", "2025-12", "2026-01", "2026-02", "2026-03")))
			.andExpect(jsonPath("$.trend[*].total").value(contains(30.0, 0, 0, 0, 900.0, 820.5)))
			.andExpect(jsonPath("$.otherCurrencies", hasSize(1)))
			.andExpect(jsonPath("$.otherCurrencies[0].total").value(12.0));
	}

	@Test
	void theRunningMonthIsComparedUpToTheSameDay() throws Exception {
		YearMonth before = YearMonth.from(TODAY).minusMonths(1);
		LocalDate sameDay = before.atDay(Math.min(TODAY.getDayOfMonth(), before.lengthOfMonth()));
		save(me, "100", "A", "Food", sameDay);
		if (sameDay.isBefore(before.atEndOfMonth())) {
			save(me, "999", "Later", "Food", sameDay.plusDays(1));
		}
		call(get("/api/summary")).andExpect(jsonPath("$.month").value(YearMonth.from(TODAY).toString()))
			.andExpect(jsonPath("$.total").value(0))
			.andExpect(jsonPath("$.previousTotal").value(100.0))
			.andExpect(jsonPath("$.previousThrough").value(sameDay.toString()));
	}

	@Test
	void budgetsShowThisMonthsSpendingAndOnlyMyOwn() throws Exception {
		budgets.set(me.getId(), category("Food"), new BigDecimal("500"), TODAY);
		budgets.set(me.getId(), null, new BigDecimal("2000"), TODAY);
		budgets.set(stranger.getId(), category("Transport"), new BigDecimal("9"), TODAY);
		save(me, "620", "DMart", "Groceries", TODAY);
		save(me, "80", "Uber", "Cab and auto", TODAY);

		call(get("/api/budgets")).andExpect(status().isOk())
			.andExpect(jsonPath("$[*].name").value(contains("Food", "Total")))
			.andExpect(jsonPath("$[*].limit").value(contains(500.0, 2000.0)))
			.andExpect(jsonPath("$[*].spent").value(contains(620.0, 700.0)));
		mvc.perform(get("/api/budgets")).andExpect(status().isUnauthorized());
	}

	@Test
	void listFiltersAndPages() throws Exception {
		save(me, "100", "Swiggy", "Food delivery", LocalDate.of(2026, 3, 2));
		save(me, "200", "DMart", "Groceries", LocalDate.of(2026, 3, 3));
		save(me, "300", "Uber", "Cab and auto", LocalDate.of(2026, 3, 4));
		save(me, "400", "100% Juice", null, LocalDate.of(2026, 4, 1));
		save(stranger, "7777", "Swiggy", "Food delivery", LocalDate.of(2026, 3, 2));

		call(get("/api/expenses")).andExpect(jsonPath("$.total").value(4))
			.andExpect(jsonPath("$.items[*].merchant").value(contains("100% Juice", "Uber", "DMart", "Swiggy")));
		call(get("/api/expenses?from=2026-03-01&to=2026-03-31&size=2&page=1"))
			.andExpect(jsonPath("$.total").value(3))
			.andExpect(jsonPath("$.items[*].merchant").value(contains("Swiggy")));
		call(get("/api/expenses?categoryId=" + category("Food").getId()))
			.andExpect(jsonPath("$.items[*].merchant").value(contains("DMart", "Swiggy")));
		call(get("/api/expenses?q=SWIG")).andExpect(jsonPath("$.total").value(1));
		call(get("/api/expenses").param("q", "0% j")).andExpect(jsonPath("$.total").value(1));
		call(get("/api/expenses").param("q", "%")).andExpect(jsonPath("$.total").value(1));
		call(get("/api/expenses?size=100000")).andExpect(jsonPath("$.size").value(100));
	}

	@Test
	void editChangesEveryFieldAndTeachesTheCategory() throws Exception {
		Transaction t = save(me, "100", "Chai Point", "Other", TODAY);
		Long snacks = category("Tea and snacks").getId();

		call(put("/api/expenses/" + t.getId()).contentType(MediaType.APPLICATION_JSON).content("""
				{"amount": 120.50, "merchant": " Chai Point ", "categoryId": %d, "date": "%s",
				 "paymentMode": "UPI", "note": "with Ravi"}""".formatted(snacks, TODAY.minusDays(1))))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.amount").value(120.5))
			.andExpect(jsonPath("$.merchant").value("Chai Point"))
			.andExpect(jsonPath("$.category").value("Tea and snacks"))
			.andExpect(jsonPath("$.date").value(TODAY.minusDays(1).toString()))
			.andExpect(jsonPath("$.paymentMode").value("UPI"))
			.andExpect(jsonPath("$.note").value("with Ravi"));

		assertThat(transactions.findById(t.getId()).orElseThrow().getAmount()).isEqualByComparingTo("120.50");
		assertThat(categorizer.categorize(me.getId(), 1, "chai point", null).source()).isEqualTo("override");
	}

	@Test
	void badEditsAreRefusedAndChangeNothing() throws Exception {
		Transaction t = save(me, "100", "Cafe", "Food", TODAY);
		Long food = category("Food").getId();
		String body = "{\"amount\": %s, \"merchant\": \"x\", \"categoryId\": %s, \"date\": \"%s\"}";
		for (String bad : new String[] {
				body.formatted("0", food, TODAY), body.formatted("-5", food, TODAY), body.formatted("1.005", food, TODAY),
				body.formatted("null", food, TODAY), body.formatted("5", "null", TODAY), body.formatted("5", 999999, TODAY),
				body.formatted("5", food, TODAY.plusDays(1)), body.formatted("5", food, "soon"), "not json" }) {
			call(put("/api/expenses/" + t.getId()).contentType(MediaType.APPLICATION_JSON).content(bad))
				.andExpect(status().isBadRequest());
		}
		assertThat(transactions.findById(t.getId()).orElseThrow().getMerchant()).isEqualTo("Cafe");
	}

	@Test
	void someoneElsesExpenseLooksLikeItDoesNotExist() throws Exception {
		Transaction theirs = save(stranger, "100", "Cafe", "Food", TODAY);
		call(put("/api/expenses/" + theirs.getId()).contentType(MediaType.APPLICATION_JSON)
			.content("{\"amount\": 1, \"categoryId\": %d, \"date\": \"%s\"}".formatted(category("Food").getId(), TODAY)))
			.andExpect(status().isNotFound());
		call(delete("/api/expenses/" + theirs.getId())).andExpect(status().isNotFound());
		assertThat(transactions.findById(theirs.getId()).orElseThrow().getAmount()).isEqualByComparingTo("100");
	}

	@Test
	void deleteRemovesTheExpense() throws Exception {
		Transaction t = save(me, "100", "Cafe", "Food", TODAY);
		call(delete("/api/expenses/" + t.getId())).andExpect(status().isNoContent());
		call(delete("/api/expenses/" + t.getId())).andExpect(status().isNotFound());
		assertThat(transactions.countByUser_Id(me.getId())).isZero();
	}

	@Test
	void categoriesComeWithTheirParent() throws Exception {
		call(get("/api/categories")).andExpect(status().isOk())
			.andExpect(jsonPath("$[?(@.name == 'Groceries')].parentId").value(category("Food").getId().intValue()));
	}

	private ResultActions call(MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request.cookie(new Cookie(SessionCookie.NAME, tokens.create(me.getId()))));
	}

	private Category category(String name) {
		return categories.findByNameIgnoreCase(name).orElseThrow();
	}

	private Transaction save(User user, String amount, String merchant, String category, LocalDate date) {
		Transaction t = new Transaction(user, new BigDecimal(amount), date);
		t.setMerchant(merchant);
		t.setCategory(category == null ? null : category(category));
		return transactions.save(t);
	}
}
