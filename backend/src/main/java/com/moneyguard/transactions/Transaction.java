package com.moneyguard.transactions;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.Check;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.UpdateTimestamp;

import com.moneyguard.categories.Category;
import com.moneyguard.messaging.InboundMessage;
import com.moneyguard.users.User;

import jakarta.persistence.Column;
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
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** One expense. Amounts are exact decimals; totals are always computed by the database. */
@Entity
@Table(name = "transactions",
		indexes = @Index(name = "idx_transactions_user_date", columnList = "user_id, txn_date DESC"))
@Check(name = "chk_transactions_amount_positive", constraints = "amount > 0")
@Check(name = "chk_transactions_confidence_range", constraints = "confidence BETWEEN 0 AND 1")
public class Transaction {

	@Id
	@GeneratedValue(strategy = GenerationType.UUID)
	private UUID id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "user_id", nullable = false)
	@OnDelete(action = OnDeleteAction.CASCADE)
	private User user;

	@NotNull
	@Positive
	@Column(nullable = false, precision = 12, scale = 2)
	private BigDecimal amount;

	@ColumnDefault("'INR'")
	@Column(nullable = false, length = 3)
	private String currency = "INR";

	@Column(length = 200)
	private String merchant;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "category_id")
	private Category category;

	@NotNull
	@Column(nullable = false)
	private LocalDate txnDate;

	@Enumerated(EnumType.STRING)
	@Column(length = 20)
	private PaymentMode paymentMode;

	/** Extraction agent's confidence, 0.00 to 1.00. */
	@DecimalMin("0.0")
	@DecimalMax("1.0")
	@Column(precision = 3, scale = 2)
	private BigDecimal confidence;

	@Column(length = 500)
	private String note;

	/** The chat message this came from; kept null if that message is deleted. */
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "source_message_id")
	@OnDelete(action = OnDeleteAction.SET_NULL)
	private InboundMessage sourceMessage;

	@CreationTimestamp
	@Column(nullable = false, updatable = false)
	private Instant createdAt;

	@UpdateTimestamp
	@Column(nullable = false)
	private Instant updatedAt;

	protected Transaction() {
	}

	public Transaction(User user, BigDecimal amount, LocalDate txnDate) {
		this.user = user;
		this.amount = amount;
		this.txnDate = txnDate;
	}

	public UUID getId() { return id; }
	public User getUser() { return user; }
	public BigDecimal getAmount() { return amount; }
	public void setAmount(BigDecimal amount) { this.amount = amount; }
	public String getCurrency() { return currency; }
	public void setCurrency(String currency) { this.currency = currency; }
	public String getMerchant() { return merchant; }
	public void setMerchant(String merchant) { this.merchant = merchant; }
	public Category getCategory() { return category; }
	public void setCategory(Category category) { this.category = category; }
	public LocalDate getTxnDate() { return txnDate; }
	public void setTxnDate(LocalDate txnDate) { this.txnDate = txnDate; }
	public PaymentMode getPaymentMode() { return paymentMode; }
	public void setPaymentMode(PaymentMode paymentMode) { this.paymentMode = paymentMode; }
	public BigDecimal getConfidence() { return confidence; }
	public void setConfidence(BigDecimal confidence) { this.confidence = confidence; }
	public String getNote() { return note; }
	public void setNote(String note) { this.note = note; }
	public InboundMessage getSourceMessage() { return sourceMessage; }
	public void setSourceMessage(InboundMessage sourceMessage) { this.sourceMessage = sourceMessage; }
	public Instant getCreatedAt() { return createdAt; }
	public Instant getUpdatedAt() { return updatedAt; }
}
