package com.moneyguard.insights;

import java.time.Instant;
import java.time.LocalDate;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.moneyguard.users.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Something the bot told a user on its own, kept so that it is told only once (FR-12). */
@Entity
@Table(name = "insights", uniqueConstraints = @UniqueConstraint(name = "uq_insights_user_kind_period",
		columnNames = { "user_id", "kind", "period_start" }))
public class Insight {

	public enum Kind {
		WEEKLY_SUMMARY
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User user;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 30)
	private Kind kind;

	@Column(nullable = false)
	private LocalDate periodStart;

	@Column(nullable = false)
	private LocalDate periodEnd;

	@Column(nullable = false, length = 2000)
	private String text;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	/** Null until the message has reached the chat. */
	private Instant sentAt;

	protected Insight() {
	}

	Insight(User user, Kind kind, LocalDate periodStart, LocalDate periodEnd, String text) {
		this.user = user;
		this.kind = kind;
		this.periodStart = periodStart;
		this.periodEnd = periodEnd;
		this.text = text;
	}

	public String getText() { return text; }
	public Instant getSentAt() { return sentAt; }
	void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
}
