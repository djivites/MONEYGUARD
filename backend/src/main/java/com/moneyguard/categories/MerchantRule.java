package com.moneyguard.categories;

import org.hibernate.annotations.ColumnDefault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** Global rule: if the merchant contains {@code pattern} (lowercase), use this category. Higher priority wins. */
@Entity
@Table(name = "merchant_rules")
public class MerchantRule {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, unique = true, length = 100)
	private String pattern;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "category_id", nullable = false)
	private Category category;

	@ColumnDefault("0")
	@Column(nullable = false)
	private int priority;

	protected MerchantRule() {
	}

	public MerchantRule(String pattern, Category category, int priority) {
		this.pattern = pattern;
		this.category = category;
		this.priority = priority;
	}

	public Long getId() { return id; }
	public String getPattern() { return pattern; }
	public Category getCategory() { return category; }
	public int getPriority() { return priority; }
}
