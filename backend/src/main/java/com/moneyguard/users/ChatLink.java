package com.moneyguard.users;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.moneyguard.common.EncryptedStringConverter;
import com.moneyguard.messaging.ChannelType;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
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

/**
 * Links a chat to a user: a Telegram chat, created on its first message (FR-8), or the website
 * chat of a user who logged in.
 */
@Entity
@Table(name = "chat_links",
		uniqueConstraints = @UniqueConstraint(name = "uq_chat_links_channel_hash",
				columnNames = { "channel", "external_id_hash" }))
public class ChatLink {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User user;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private ChannelType channel;

	/** HMAC-SHA256 hex of the chat id, for lookups. */
	@Column(nullable = false, length = 64)
	private String externalIdHash;

	/** The chat id itself, encrypted at rest; needed to send messages (e.g. weekly summaries). */
	@Convert(converter = EncryptedStringConverter.class)
	@Column(length = 200)
	private String chatId;

	private Instant verifiedAt;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected ChatLink() {
	}

	public ChatLink(User user, ChannelType channel, String externalIdHash, String chatId) {
		this.user = user;
		this.channel = channel;
		this.externalIdHash = externalIdHash;
		this.chatId = chatId;
	}

	public Long getId() { return id; }
	public User getUser() { return user; }
	public ChannelType getChannel() { return channel; }
	public String getExternalIdHash() { return externalIdHash; }
	public String getChatId() { return chatId; }
	public Instant getVerifiedAt() { return verifiedAt; }
	public void setVerifiedAt(Instant verifiedAt) { this.verifiedAt = verifiedAt; }
	public Instant getCreatedAt() { return createdAt; }
}
