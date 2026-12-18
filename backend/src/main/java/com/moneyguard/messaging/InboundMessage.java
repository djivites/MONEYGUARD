package com.moneyguard.messaging;

import java.time.Instant;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.moneyguard.common.EncryptedStringConverter;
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
import jakarta.persistence.UniqueConstraint;

/**
 * Row in {@code messages}: one per received chat message. The unique key on
 * (channel, external_message_id) makes processing idempotent (FR-13).
 */
@Entity
@Table(name = "messages",
		uniqueConstraints = @UniqueConstraint(name = "uq_messages_channel_external",
				columnNames = { "channel", "external_message_id" }),
		indexes = @Index(name = "idx_messages_status", columnList = "status"))
public class InboundMessage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ChannelType channel;

	@Column(nullable = false, length = 128)
	private String externalMessageId;

	/** Null until the sender is linked to a user. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User user;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MessageType type;

	@Enumerated(EnumType.STRING)
	@ColumnDefault("'RECEIVED'")
	@Column(nullable = false, length = 20)
	private MessageStatus status = MessageStatus.RECEIVED;

	@ColumnDefault("0")
	@Column(nullable = false)
	private int attempts;

	@Column(nullable = false)
	private Instant receivedAt;

	private Instant processedAt;

	/**
	 * The full message, encrypted, kept only until it is processed so a failed attempt can be
	 * retried without losing it (NFR reliability). Cleared afterwards (minimal retention).
	 */
	@Convert(converter = EncryptedStringConverter.class)
	@Column(length = 12000)
	private String payload;

	/** Short reason for the last failure, without message content. */
	@Column(length = 300)
	private String lastError;

	protected InboundMessage() {
	}

	public InboundMessage(ChannelType channel, String externalMessageId, MessageType type, Instant receivedAt) {
		this.channel = channel;
		this.externalMessageId = externalMessageId;
		this.type = type;
		this.receivedAt = receivedAt;
	}

	public Long getId() { return id; }
	public ChannelType getChannel() { return channel; }
	public String getExternalMessageId() { return externalMessageId; }
	public User getUser() { return user; }
	public void setUser(User user) { this.user = user; }
	public MessageType getType() { return type; }
	public MessageStatus getStatus() { return status; }
	public int getAttempts() { return attempts; }
	public Instant getReceivedAt() { return receivedAt; }
	public Instant getProcessedAt() { return processedAt; }
	public String getPayload() { return payload; }
	public void setPayload(String payload) { this.payload = payload; }
	public String getLastError() { return lastError; }

	public void markProcessing() {
		this.status = MessageStatus.PROCESSING;
		this.attempts++;
	}

	public void markProcessed() {
		this.status = MessageStatus.PROCESSED;
		this.processedAt = Instant.now();
		this.payload = null;
		this.lastError = null;
	}

	public void markFailed(String reason) {
		this.status = MessageStatus.FAILED;
		this.lastError = reason == null ? null : reason.substring(0, Math.min(reason.length(), 300));
	}

	/** Gives up on the message and drops its content. */
	public void abandon() {
		this.payload = null;
	}
}
