package com.moneyguard.conversation;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.moneyguard.common.FieldEncryptor;

/** Keeps the unsure message in Redis, encrypted, for {@link SplitFollowUp#TTL}. */
@Component
public class RedisSplitFollowUp implements SplitFollowUp {

	private static final String PREFIX = "mg:split-followup:";

	private final StringRedisTemplate redis;
	private final FieldEncryptor encryptor;

	public RedisSplitFollowUp(StringRedisTemplate redis, FieldEncryptor encryptor) {
		this.redis = redis;
		this.encryptor = encryptor;
	}

	@Override
	public void remember(UUID userId, String text) {
		if (text.length() <= MAX_LENGTH) {
			redis.opsForValue().set(PREFIX + userId, encryptor.encrypt(text), TTL);
		}
	}

	@Override
	public boolean waiting(UUID userId) {
		return Boolean.TRUE.equals(redis.hasKey(PREFIX + userId));
	}

	@Override
	public Optional<String> take(UUID userId) {
		return Optional.ofNullable(redis.opsForValue().getAndDelete(PREFIX + userId)).map(encryptor::decrypt);
	}
}
