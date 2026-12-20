package com.moneyguard.budgets;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.moneyguard.budgets.BudgetService.Status;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.common.Money;

/**
 * Understands messages about budgets: "food budget 5000", "monthly budget 20k", "remove food budget",
 * "budget". Rules are enough here, so no AI is used. A word it does not know makes it ask instead of
 * guessing, because "swiggy budget 2000" must not become a budget for everything.
 */
@Component
public class BudgetChat {

	private static final Pattern AMOUNT = Pattern.compile(
			"(?<![\\p{L}\\d.,])(?:₹|rs\\.?)?\\s*(\\d[\\d,]*(?:\\.\\d{1,2})?)\\s*(k|thousand|hazaa?r|lakh|lac)?(?![\\p{L}\\d])");
	private static final Pattern REMOVE = Pattern.compile("\\b(remove|delete|cancel|clear|stop|hatao|hata)\\b");
	private static final BigDecimal MAX = new BigDecimal("1000000000");

	/** Everyday words for categories, next to the category names themselves. */
	private static final Map<String, String> OTHER_WORDS = Map.ofEntries(Map.entry("grocery", "Groceries"),
			Map.entry("kirana", "Groceries"), Map.entry("petrol", "Fuel"), Map.entry("diesel", "Fuel"),
			Map.entry("restaurant", "Eating out"), Map.entry("restaurants", "Eating out"),
			Map.entry("khana", "Food"), Map.entry("khane", "Food"), Map.entry("cab", "Cab and auto"),
			Map.entry("cabs", "Cab and auto"), Map.entry("auto", "Cab and auto"), Map.entry("movies", "Movies and events"),
			Map.entry("mobile", "Mobile and internet"), Map.entry("internet", "Mobile and internet"),
			Map.entry("medicine", "Medicines"), Map.entry("clothes", "Clothing"), Map.entry("snacks", "Tea and snacks"),
			Map.entry("subscription", "Subscriptions"));

	private static final Set<String> FILLER = Set.of("set", "my", "a", "an", "the", "for", "on", "of", "to", "is", "in",
			"monthly", "month", "months", "per", "this", "every", "each", "budget", "budgets", "rs", "rupees", "rupaye",
			"inr", "limit", "overall", "total", "all", "everything", "please", "make", "change", "update", "keep", "as",
			"ka", "ke", "ki", "ko", "liye", "mera", "meri", "karo", "kar", "do", "rakho", "mahine", "new", "add", "be",
			"बजट", "का", "के", "की", "को", "लिए", "रुपये", "रुपए", "महीने");

	private final BudgetService budgets;
	private final CategoryRepository categories;

	BudgetChat(BudgetService budgets, CategoryRepository categories) {
		this.budgets = budgets;
		this.categories = categories;
	}

	public String reply(UUID userId, String message, LocalDate today) {
		String text = " " + message.toLowerCase(Locale.ROOT).trim() + " ";

		BigDecimal amount = null;
		Matcher number = AMOUNT.matcher(text);
		if (number.find()) {
			amount = amountOf(number);
			text = text.substring(0, number.start()) + " " + text.substring(number.end());
		}
		boolean remove = REMOVE.matcher(text).find();
		if (amount == null && !remove) {
			return overview(userId, today);
		}

		Category category = null;
		List<Category> all = categories.findAllByOrderByIdAsc().stream()
			.sorted(Comparator.comparingInt((Category c) -> -c.getName().length())).toList();
		for (Category c : all) {
			String name = " " + c.getName().toLowerCase(Locale.ROOT) + " ";
			if (text.contains(name)) {
				category = c;
				text = text.replace(name, " ");
				break;
			}
		}
		String unknown = null;
		for (String word : REMOVE.matcher(text).replaceAll(" ").split("[^\\p{L}\\p{M}\\d]+")) {
			String known = OTHER_WORDS.get(word);
			if (known != null && category == null) {
				category = all.stream().filter(c -> c.getName().equals(known)).findFirst().orElse(null);
			}
			else if (!word.isEmpty() && !FILLER.contains(word)) {
				unknown = word;
			}
		}
		if (unknown != null || amount != null && (amount.signum() <= 0 || amount.compareTo(MAX) > 0)) {
			return notUnderstood();
		}

		String name = category == null ? "total" : category.getName();
		if (remove) {
			return budgets.remove(userId, category) ? "🗑️ Removed your " + name + " budget."
					: "You have no " + name + " budget.";
		}
		Status status = budgets.set(userId, category, amount, today);
		return "🎯 " + (category == null ? "Total" : name) + " budget set to " + Money.format(amount, Money.RUPEES)
				+ " a month. Spent so far this month: " + Money.format(status.spent(), Money.RUPEES) + " ("
				+ status.percent() + "%)." + (status.isOver() ? "\n🚨 You're already over it." : "");
	}

	private String overview(UUID userId, LocalDate today) {
		List<Status> all = budgets.all(userId, today);
		if (all.isEmpty()) {
			return "🎯 You have no budgets yet. Set one like \"food budget 5000\", or \"monthly budget 20000\" for everything.";
		}
		return all.stream().map(s -> "• " + s.line()).collect(Collectors.joining("\n", "🎯 Your budgets this month:\n",
				"\nChange one like \"food budget 5000\", or send \"remove food budget\"."));
	}

	private String notUnderstood() {
		return "🎯 I can set a budget for everything (\"monthly budget 20000\") or for one category (\"food budget 5000\").\n"
				+ "Categories: " + categories.findByParentIsNullOrderByIdAsc().stream().map(Category::getName)
					.collect(Collectors.joining(", "))
				+ ", and smaller ones like Groceries or Fuel.\nIf this was an expense, send it again without the word \"budget\".";
	}

	private static BigDecimal amountOf(Matcher number) {
		BigDecimal value = new BigDecimal(number.group(1).replace(",", ""));
		String unit = number.group(2);
		return (unit == null ? value : value.multiply(unit.startsWith("la") ? new BigDecimal(100_000)
				: new BigDecimal(1000))).setScale(2);
	}
}
