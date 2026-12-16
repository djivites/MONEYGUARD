package com.moneyguard.audit;

import java.math.BigDecimal;
import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.type.SqlTypes;

import com.moneyguard.users.User;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** One agent decision: which agent, what it saw (by reference), what it returned. */
@Entity
@Table(name = "audit_log",
		indexes = @Index(name = "idx_audit_log_user_created", columnList = "user_id, created_at DESC"))
public class AuditLog {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User user;

	@Column(nullable = false, length = 40)
	private String agent;

	/** A pointer such as "message:42", never the raw (possibly personal) input. */
	@Column(length = 200)
	private String inputRef;

	/** Agent output as JSON; stored in a PostgreSQL jsonb column. */
	@JdbcTypeCode(SqlTypes.JSON)
	private String output;

	@Column(precision = 3, scale = 2)
	private BigDecimal confidence;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected AuditLog() {
	}

	public AuditLog(User user, String agent, String inputRef, String outputJson, BigDecimal confidence) {
		this.user = user;
		this.agent = agent;
		this.inputRef = inputRef;
		this.output = outputJson;
		this.confidence = confidence;
	}

	public Long getId() { return id; }
	public User getUser() { return user; }
	public String getAgent() { return agent; }
	public String getInputRef() { return inputRef; }
	public String getOutput() { return output; }
	public BigDecimal getConfidence() { return confidence; }
	public Instant getCreatedAt() { return createdAt; }
}
