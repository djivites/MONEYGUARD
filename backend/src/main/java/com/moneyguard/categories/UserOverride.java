package com.moneyguard.categories;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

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

/** A user's own merchant -> category choice; checked before global rules (FR-7). */
@Entity
@Table(name = "user_overrides",
		uniqueConstraints = @UniqueConstraint(name = "uq_user_overrides_user_merchant",
				columnNames = { "user_id", "merchant" }))
public class UserOverride {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User user;

	/** Normalized (lowercase, trimmed) merchant name. */
	@Column(nullable = false, length = 200)
	private String merchant;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "category_id", nullable = false)
	private Category category;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected UserOverride() {
	}

	public UserOverride(User user, String merchant, Category category) {
		this.user = user;
		this.merchant = merchant;
		this.category = category;
	}

	public Long getId() { return id; }
	public User getUser() { return user; }
	public String getMerchant() { return merchant; }
	public Category getCategory() { return category; }
	public void setCategory(Category category) { this.category = category; }
	public Instant getCreatedAt() { return createdAt; }
}
