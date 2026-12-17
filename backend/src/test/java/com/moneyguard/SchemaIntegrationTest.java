package com.moneyguard;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.moneyguard.audit.AuditLog;
import com.moneyguard.audit.AuditLogRepository;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.categories.CategorySeeder;
import com.moneyguard.categories.MerchantRuleRepository;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.InboundMessage;
import com.moneyguard.messaging.InboundMessageRepository;
import com.moneyguard.messaging.MessageType;
import com.moneyguard.transactions.PaymentMode;
import com.moneyguard.transactions.Transaction;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.ChatLink;
import com.moneyguard.users.ChatLinkRepository;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

import jakarta.validation.ConstraintViolationException;

/** Hibernate builds the schema from the entities; these tests check the rules it generated. */
@IntegrationTest
class SchemaIntegrationTest {

	@Autowired UserRepository users;
	@Autowired ChatLinkRepository chatLinks;
	@Autowired InboundMessageRepository messages;
	@Autowired TransactionRepository transactions;
	@Autowired CategoryRepository categories;
	@Autowired MerchantRuleRepository merchantRules;
	@Autowired AuditLogRepository auditLogs;
	@Autowired CategorySeeder seeder;
	@Autowired JdbcTemplate jdbc;

	@Test
	void seedDataIsLoaded() {
		assertThat(categories.findByParentIsNull()).extracting("name").contains("Food", "Transport", "Other");
		assertThat(categories.findByNameIgnoreCase("food delivery")).isPresent();
		assertThat(merchantRules.findAllByOrderByPriorityDesc()).first()
			.extracting("pattern").isEqualTo("swiggy instamart");
	}

	@Test
	void seedingTwiceAddsNothing() {
		long before = categories.count() + merchantRules.count();
		seeder.run(null);
		assertThat(categories.count() + merchantRules.count()).isEqualTo(before);
	}

	@Test
	void duplicateMessageIdIsRejected() {
		messages.saveAndFlush(new InboundMessage(ChannelType.TELEGRAM, "dup-1", MessageType.TEXT, Instant.now()));

		assertThatThrownBy(() -> messages.saveAndFlush(
				new InboundMessage(ChannelType.TELEGRAM, "dup-1", MessageType.TEXT, Instant.now())))
			.isInstanceOf(DataIntegrityViolationException.class);
		assertThat(messages.existsByChannelAndExternalMessageId(ChannelType.TELEGRAM, "dup-1")).isTrue();
	}

	@Test
	void deletingAUserRemovesAllTheirData() {
		User user = users.save(new User());
		chatLinks.save(new ChatLink(user, ChannelType.TELEGRAM, "a".repeat(64), "42"));
		Transaction txn = new Transaction(user, new BigDecimal("250.00"), LocalDate.now());
		txn.setMerchant("Lunch");
		txn.setPaymentMode(PaymentMode.UPI);
		txn.setCategory(categories.findByNameIgnoreCase("Eating out").orElseThrow());
		txn.setConfidence(new BigDecimal("0.95"));
		transactions.save(txn);
		auditLogs.save(new AuditLog(user, "extraction", "message:1", "{\"amount\":250}", new BigDecimal("0.95")));

		users.deleteById(user.getId());
		users.flush();

		// Removed by the database's ON DELETE CASCADE, generated from @OnDelete.
		assertThat(chatLinks.countByUser_Id(user.getId())).isZero();
		assertThat(transactions.countByUser_Id(user.getId())).isZero();
		assertThat(auditLogs.countByUser_Id(user.getId())).isZero();
	}

	@Test
	void chatIdIsEncryptedAtRest() {
		User user = users.save(new User());
		ChatLink link = chatLinks.saveAndFlush(new ChatLink(user, ChannelType.TELEGRAM, "b".repeat(64), "987654321"));

		// Raw read on purpose: JPA would return the decrypted value.
		String stored = jdbc.queryForObject("SELECT chat_id FROM chat_links WHERE id = ?", String.class, link.getId());
		assertThat(stored).startsWith("v1:").doesNotContain("987654321");
		assertThat(chatLinks.findById(link.getId()).orElseThrow().getChatId()).isEqualTo("987654321");
	}

	@Test
	void amountMustBePositive() {
		User user = users.save(new User());
		assertThatThrownBy(() -> transactions.saveAndFlush(
				new Transaction(user, new BigDecimal("-5"), LocalDate.now())))
			.isInstanceOf(ConstraintViolationException.class);
	}

	@Test
	void confidenceMustBeBetweenZeroAndOne() {
		User user = users.save(new User());
		Transaction txn = new Transaction(user, new BigDecimal("10"), LocalDate.now());
		txn.setConfidence(new BigDecimal("1.5"));
		assertThatThrownBy(() -> transactions.saveAndFlush(txn))
			.isInstanceOf(ConstraintViolationException.class);
	}
}
