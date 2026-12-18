package com.moneyguard.agents;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.moneyguard.audit.AuditService;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.categories.MerchantRule;
import com.moneyguard.categories.MerchantRuleRepository;
import com.moneyguard.categories.UserOverride;
import com.moneyguard.categories.UserOverrideRepository;
import com.moneyguard.users.UserRepository;

/**
 * Picks a category (FR-7): the user's own correction for this merchant first, then the global
 * merchant rules, then the extraction model's suggestion, then "Other". Learns a user's
 * correction so the same merchant is categorized their way next time.
 */
@Component
public class CategorizerAgent {

	static final String AGENT = "categorizer";
	static final String FALLBACK = "Other";

	/**
	 * @param source override, rule, llm or default
	 */
	public record Result(Category category, String source, double confidence) {
	}

	record AuditView(String merchant, String category, String source) {
	}

	private final UserOverrideRepository overrides;
	private final MerchantRuleRepository rules;
	private final CategoryRepository categories;
	private final UserRepository users;
	private final AuditService audit;

	public CategorizerAgent(UserOverrideRepository overrides, MerchantRuleRepository rules,
			CategoryRepository categories, UserRepository users, AuditService audit) {
		this.overrides = overrides;
		this.rules = rules;
		this.categories = categories;
		this.users = users;
		this.audit = audit;
	}

	@Transactional(readOnly = true)
	public Result categorize(UUID userId, long messageId, String merchant, String llmHint) {
		Result result = decide(userId, merchant, llmHint);
		audit.record(userId, AGENT, "message:" + messageId,
				new AuditView(merchant, result.category().getName(), result.source()), result.confidence());
		return result;
	}

	private Result decide(UUID userId, String merchant, String llmHint) {
		String key = normalize(merchant);
		if (key != null) {
			var own = overrides.findByUser_IdAndMerchant(userId, key);
			if (own.isPresent()) {
				return new Result(own.get().getCategory(), "override", 1.0);
			}
			for (MerchantRule rule : rules.findAllByOrderByPriorityDesc()) {
				if (Pattern.compile("\\b" + Pattern.quote(rule.getPattern()) + "\\b").matcher(key).find()) {
					return new Result(rule.getCategory(), "rule", 0.95);
				}
			}
		}
		if (llmHint != null) {
			var hinted = categories.findByNameIgnoreCase(llmHint);
			if (hinted.isPresent()) {
				return new Result(hinted.get(), "llm", 0.8);
			}
		}
		return new Result(categories.findByNameIgnoreCase(FALLBACK).orElseThrow(), "default", 0.5);
	}

	/** Remembers the user's choice for this merchant (creates or updates the override). */
	@Transactional
	public void learn(UUID userId, String merchant, Category category) {
		String key = normalize(merchant);
		if (key == null) {
			return;
		}
		overrides.findByUser_IdAndMerchant(userId, key).ifPresentOrElse(
				existing -> existing.setCategory(category),
				() -> overrides.save(new UserOverride(users.getReferenceById(userId), key, category)));
	}

	static String normalize(String merchant) {
		if (merchant == null || merchant.isBlank()) {
			return null;
		}
		return merchant.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
	}
}
