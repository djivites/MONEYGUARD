package com.moneyguard.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.moneyguard.agents.SpendingQuestion;
import com.moneyguard.agents.SpendingQuestion.Kind;
import com.moneyguard.insights.RedisQuestionMemory;

/** Needs the local Redis from backend/.env. */
@LiveTest
class RedisQuestionMemoryLiveTest {

	@Autowired RedisQuestionMemory memory;
	@Autowired StringRedisTemplate redis;

	@Test
	void remembersTheLastQuestionEncryptedForAWhile() {
		UUID user = UUID.randomUUID();
		var question = new SpendingQuestion(Kind.TOTAL, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 20), null, null,
				"Food", "Swiggy", null, 5);
		memory.remember(user, question);

		assertThat(memory.last(user)).contains(question);
		assertThat(redis.opsForValue().get("mg:question:" + user)).doesNotContain("Swiggy");
		assertThat(redis.getExpire("mg:question:" + user)).isBetween(1L, 1800L);
		redis.delete("mg:question:" + user);
	}
}
