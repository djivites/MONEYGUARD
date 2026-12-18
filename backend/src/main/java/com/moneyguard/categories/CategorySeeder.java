package com.moneyguard.categories;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads the starting categories and Indian merchant rules on startup through JPA.
 * Idempotent: only rows that are missing are inserted, so adding an entry here and
 * restarting is all it takes to extend the list.
 */
@Component
public class CategorySeeder implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(CategorySeeder.class);

	/** Top-level category -> its sub-categories. */
	static final Map<String, List<String>> CATEGORIES = new LinkedHashMap<>();
	static {
		CATEGORIES.put("Food", List.of("Groceries", "Eating out", "Food delivery", "Tea and snacks"));
		CATEGORIES.put("Transport", List.of("Fuel", "Cab and auto", "Public transport"));
		CATEGORIES.put("Shopping", List.of("Clothing", "Electronics", "Online shopping"));
		CATEGORIES.put("Bills", List.of("Mobile and internet", "Electricity", "Subscriptions"));
		CATEGORIES.put("Housing", List.of("Rent"));
		CATEGORIES.put("Entertainment", List.of("Movies and events"));
		CATEGORIES.put("Health", List.of("Medicines", "Doctor"));
		CATEGORIES.put("Education", List.of("Fees and books"));
		CATEGORIES.put("Travel", List.of("Flights and trains", "Hotels"));
		CATEGORIES.put("Personal care", List.of());
		CATEGORIES.put("Gifts and donations", List.of());
		CATEGORIES.put("Other", List.of());
	}

	record Rule(String pattern, String category, int priority) {
	}

	/** Lowercase merchant substring -> category. Higher priority wins ("swiggy instamart" beats "swiggy"). */
	static final List<Rule> MERCHANT_RULES = List.of(
			new Rule("swiggy instamart", "Groceries", 10),
			new Rule("swiggy", "Food delivery", 5),
			new Rule("zomato", "Food delivery", 5),
			new Rule("blinkit", "Groceries", 5),
			new Rule("zepto", "Groceries", 5),
			new Rule("bigbasket", "Groceries", 5),
			new Rule("dmart", "Groceries", 5),
			new Rule("uber", "Cab and auto", 5),
			new Rule("ola", "Cab and auto", 1),
			new Rule("rapido", "Cab and auto", 5),
			new Rule("auto", "Cab and auto", 1),
			new Rule("metro", "Public transport", 3),
			new Rule("irctc", "Flights and trains", 5),
			new Rule("indigo", "Flights and trains", 5),
			new Rule("petrol", "Fuel", 5),
			new Rule("indian oil", "Fuel", 5),
			new Rule("hp petrol", "Fuel", 6),
			new Rule("amazon prime", "Subscriptions", 10),
			new Rule("prime video", "Subscriptions", 10),
			new Rule("amazon", "Online shopping", 3),
			new Rule("flipkart", "Online shopping", 3),
			new Rule("myntra", "Clothing", 5),
			new Rule("netflix", "Subscriptions", 5),
			new Rule("spotify", "Subscriptions", 5),
			new Rule("hotstar", "Subscriptions", 5),
			new Rule("jio", "Mobile and internet", 5),
			new Rule("airtel", "Mobile and internet", 5),
			new Rule("bookmyshow", "Movies and events", 5),
			new Rule("apollo", "Medicines", 4),
			new Rule("pharmeasy", "Medicines", 5),
			new Rule("chai", "Tea and snacks", 2),
			new Rule("tea", "Tea and snacks", 1));

	private final CategoryRepository categories;
	private final MerchantRuleRepository merchantRules;

	public CategorySeeder(CategoryRepository categories, MerchantRuleRepository merchantRules) {
		this.categories = categories;
		this.merchantRules = merchantRules;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		long before = categories.count() + merchantRules.count();

		CATEGORIES.forEach((parentName, children) -> {
			Category parent = findOrCreate(parentName, null);
			children.forEach(child -> findOrCreate(child, parent));
		});

		for (Rule rule : MERCHANT_RULES) {
			if (!merchantRules.existsByPattern(rule.pattern())) {
				Category category = categories.findByNameIgnoreCase(rule.category())
					.orElseThrow(() -> new IllegalStateException("Unknown category in rule: " + rule.category()));
				merchantRules.save(new MerchantRule(rule.pattern(), category, rule.priority()));
			}
		}

		long added = categories.count() + merchantRules.count() - before;
		if (added > 0) {
			log.info("Seeded {} categories and merchant rules", added);
		}
	}

	private Category findOrCreate(String name, Category parent) {
		return categories.findByNameIgnoreCase(name).orElseGet(() -> categories.save(new Category(name, parent)));
	}
}
