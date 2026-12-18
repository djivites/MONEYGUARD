package com.moneyguard.auth;

import java.time.Duration;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Fixed-window counter in Redis, shared by all app instances. */
@Component
class RedisRateLimiter implements RateLimiter {

	private static final String PREFIX = "mg:rate:";

	private final StringRedisTemplate redis;

	RedisRateLimiter(StringRedisTemplate redis) {
		this.redis = redis;
	}

	@Override
	public boolean tryUse(String key, int limit, Duration window) {
		String name = PREFIX + key;
		// Created together with its expiry, so a crash can never leave a counter that lasts forever.
		redis.opsForValue().setIfAbsent(name, "0", window);
		Long used = redis.opsForValue().increment(name);
		if (used != null && used == 1) {
			redis.expire(name, window); // the old counter may have expired between the two calls
		}
		return used != null && used <= limit;
	}
}
