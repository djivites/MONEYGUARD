package com.moneyguard.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;

import com.moneyguard.auth.LoginCodeStore;
import com.moneyguard.auth.RateLimiter;

/** Needs the local Redis from backend/.env. */
@LiveTest
class RedisAuthLiveTest {

	@Autowired LoginCodeStore codes;
	@Autowired RateLimiter limiter;
	@Autowired StringRedisTemplate redis;

	@Test
	void codesExpireAndAreTakenOnce() {
		String hash = "test-" + UUID.randomUUID();
		UUID user = UUID.randomUUID();
		codes.save(hash, user, Duration.ofMinutes(1));
		assertThat(redis.getExpire("mg:login:" + hash)).isBetween(1L, 60L);
		assertThat(codes.take(hash)).contains(user);
		assertThat(codes.take(hash)).isEmpty();
	}

	@Test
	void limiterBlocksAfterTheLimit() {
		String key = "test-" + UUID.randomUUID();
		assertThat(limiter.tryUse(key, 2, Duration.ofMinutes(1))).isTrue();
		assertThat(limiter.tryUse(key, 2, Duration.ofMinutes(1))).isTrue();
		assertThat(limiter.tryUse(key, 2, Duration.ofMinutes(1))).isFalse();
		assertThat(redis.getExpire("mg:rate:" + key)).isBetween(1L, 60L);
		redis.delete("mg:rate:" + key);
	}
}
