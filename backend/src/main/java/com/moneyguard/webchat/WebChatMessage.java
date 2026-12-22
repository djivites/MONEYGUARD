package com.moneyguard.webchat;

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
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * One line of the chat on the website, from the user or from MoneyGuard. Telegram keeps its own
 * chat history; this table exists only so the website can show its chat. The text is encrypted
 * and lines older than {@link WebChat#KEEP_FOR} are removed.
 */
@Entity
@Table(name = "web_chat_messages", indexes = @Index(name = "idx_web_chat_user", columnList = "user_id, id"))
public class WebChatMessage {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User user;

	@Column(nullable = false)
	private boolean fromBot;

	@Convert(converter = EncryptedStringConverter.class)
	@Column(nullable = false, length = 20000)
	private String text;

	/** Rows of reply buttons as JSON, only on MoneyGuard's lines; ids hold no personal data. */
	@Column(length = 4000)
	private String buttons;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	protected WebChatMessage() {
	}

	WebChatMessage(User user, boolean fromBot, String text, String buttons) {
		this.user = user;
		this.fromBot = fromBot;
		this.text = text;
		this.buttons = buttons;
	}

	public Long getId() { return id; }
	public User getUser() { return user; }
	public boolean isFromBot() { return fromBot; }
	public String getText() { return text; }
	public String getButtons() { return buttons; }
	public Instant getCreatedAt() { return createdAt; }

	void replace(String text, String buttons) {
		this.text = text;
		this.buttons = buttons;
	}
}
