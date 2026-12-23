package com.moneyguard.friends;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.Check;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.moneyguard.common.EncryptedStringConverter;
import com.moneyguard.transactions.Transaction;
import com.moneyguard.users.User;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One line in the record between the user and a friend. A positive amount means the friend owes
 * the user more (the user paid for them, or paid them back); a negative amount means the user
 * owes the friend more. The balance with a friend is the sum of their lines.
 * <p>
 * A line that came with an expense points to it, and goes when that expense is undone or deleted.
 */
@Entity
@Table(name = "friend_entries", indexes = @Index(name = "idx_friend_entries_user", columnList = "user_id, friend_id"))
@Check(name = "chk_friend_entries_amount_not_zero", constraints = "amount <> 0")
public class FriendEntry {

	public enum Kind {
		/** A shared bill: one side paid, both had a share. */
		SPLIT,
		/** Money paid back, to settle up. Not an expense. */
		SETTLEMENT
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User user;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "friend_id", nullable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Friend friend;

	/** The user's share of the bill, saved as their expense; null for settlements and pure loans. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "transaction_id")
	@OnDelete(action = OnDeleteAction.CASCADE)
	private Transaction transaction;

	/** The same for every line one message wrote, so one Undo removes them together. */
	@Column(nullable = false)
	private UUID groupId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private Kind kind;

	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal amount;

	/** What it was for, such as "Lunch". */
	@Convert(converter = EncryptedStringConverter.class)
	@Column(length = 600)
	private String what;

	@Column(nullable = false)
	private LocalDate date;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected FriendEntry() {
	}

	FriendEntry(User user, Friend friend, Transaction transaction, UUID groupId, Kind kind, BigDecimal amount,
			String what, LocalDate date) {
		this.user = user;
		this.groupId = groupId;
		this.friend = friend;
		this.transaction = transaction;
		this.kind = kind;
		this.amount = amount;
		this.what = what;
		this.date = date;
	}

	public Long getId() { return id; }
	public Friend getFriend() { return friend; }
	public UUID getGroupId() { return groupId; }
	public Kind getKind() { return kind; }
	public BigDecimal getAmount() { return amount; }
	public String getWhat() { return what; }
	public LocalDate getDate() { return date; }
	public Instant getCreatedAt() { return createdAt; }
}
