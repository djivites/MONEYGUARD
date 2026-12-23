package com.moneyguard.friends;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.moneyguard.common.EncryptedStringConverter;
import com.moneyguard.users.User;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * A friend the user shares costs with. Only a name in the user's own records: friends need no
 * account and are never contacted. The name is encrypted, so lookups happen in Java; a user has
 * only a handful of friends.
 */
@Entity
@Table(name = "friends")
public class Friend {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User user;

	@Convert(converter = EncryptedStringConverter.class)
	@Column(nullable = false, length = 300)
	private String name;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected Friend() {
	}

	Friend(User user, String name) {
		this.user = user;
		this.name = name;
	}

	public Long getId() { return id; }
	public User getUser() { return user; }
	public String getName() { return name; }
	public Instant getCreatedAt() { return createdAt; }
}
