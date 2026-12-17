package com.moneyguard.conversation;

import java.util.Optional;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.moneyguard.common.FieldEncryptor;

import tools.jackson.databind.json.JsonMapper;

/** Keeps drafts in Redis, encrypted, expiring after {@link PendingExpenseStore#TTL}. */
@Component
public class RedisPendingExpenseStore implements PendingExpenseStore {

	private static final String PREFIX = "mg:pending:";

	private final StringRedisTemplate redis;
	private final FieldEncryptor encryptor;
	private final JsonMapper json;

	public RedisPendingExpenseStore(StringRedisTemplate redis, FieldEncryptor encryptor, JsonMapper json) {
		this.redis = redis;
		this.encryptor = encryptor;
		this.json = json;
	}

	@Override
	public void save(PendingExpense pending) {
		redis.opsForValue().set(PREFIX + pending.token(), encryptor.encrypt(json.writeValueAsString(pending)), TTL);
	}

	@Override
	public Optional<PendingExpense> find(String token) {
		String stored = redis.opsForValue().get(PREFIX + token);
		return stored == null ? Optional.empty()
				: Optional.of(json.readValue(encryptor.decrypt(stored), PendingExpense.class));
	}

	@Override
	public void delete(String token) {
		redis.delete(PREFIX + token);
	}
}
