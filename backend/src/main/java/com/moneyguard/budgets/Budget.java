package com.moneyguard.budgets;

import java.math.BigDecimal;

import org.hibernate.annotations.Check;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.moneyguard.categories.Category;
import com.moneyguard.users.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** The most a user wants to spend per calendar month, in rupees (FR-15). */
@Entity
@Table(name = "budgets", uniqueConstraints = @UniqueConstraint(name = "uq_budgets_user_category",
		columnNames = { "user_id", "category_id" }))
@Check(name = "chk_budgets_amount_positive", constraints = "amount > 0")
public class Budget {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User user;

	/** Null for the budget over all spending. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "category_id")
	private Category category;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal amount;

	protected Budget() {
	}

	Budget(User user, Category category, BigDecimal amount) {
		this.user = user;
		this.category = category;
		this.amount = amount;
	}

	public Category getCategory() { return category; }
	public BigDecimal getAmount() { return amount; }
	void setAmount(BigDecimal amount) { this.amount = amount; }
}
