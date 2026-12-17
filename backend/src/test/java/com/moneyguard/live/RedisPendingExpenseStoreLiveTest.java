package com.moneyguard.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.moneyguard.conversation.PendingExpense;
import com.moneyguard.conversation.RedisPendingExpenseStore;

/** Needs the local Redis from backend/.env. */
@LiveTest
class RedisPendingExpenseStoreLiveTest {

	@Autowired RedisPendingExpenseStore store;
	@Autowired StringRedisTemplate redis;

	@Test
	void storesEncryptedWithExpiryAndDeletes() {
		String token = PendingExpense.newToken();
		store.save(new PendingExpense(token, UUID.randomUUID(), 1, new BigDecimal("250.00"), "INR", "lunch",
				LocalDate.now(), null, 5L, 0.6));

		String raw = redis.opsForValue().get("mg:pending:" + token);
		assertThat(raw).startsWith("v1:").doesNotContain("lunch");
		assertThat(redis.getExpire("mg:pending:" + token)).isPositive();
		assertThat(store.find(token)).map(PendingExpense::merchant).contains("lunch");

		store.delete(token);
		assertThat(store.find(token)).isEmpty();
	}
}
