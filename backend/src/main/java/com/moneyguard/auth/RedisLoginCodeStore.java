package com.moneyguard.auth;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
class RedisLoginCodeStore implements LoginCodeStore {

	private static final String PREFIX = "mg:login:";

	private final StringRedisTemplate redis;

	RedisLoginCodeStore(StringRedisTemplate redis) {
		this.redis = redis;
	}

	@Override
	public void save(String codeHash, UUID userId, Duration ttl) {
		redis.opsForValue().set(PREFIX + codeHash, userId.toString(), ttl);
	}

	@Override
	public Optional<UUID> take(String codeHash) {
		return Optional.ofNullable(redis.opsForValue().getAndDelete(PREFIX + codeHash)).map(UUID::fromString);
	}
}
