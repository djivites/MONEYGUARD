package com.moneyguard.conversation;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.moneyguard.common.FieldEncryptor;

import tools.jackson.databind.json.JsonMapper;

/** Keeps drafts in Redis, encrypted, expiring after {@link PendingExpenseStore#TTL}. */
@Component
public class RedisPendingExpenseStore implements PendingExpenseStore {

	private static final String PREFIX = "mg:pending:";
	private static final String AMOUNT_PREFIX = "mg:awaiting-amount:";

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

	@Override
	public void awaitAmount(UUID userId, AwaitedAmount awaited) {
		redis.opsForValue().set(AMOUNT_PREFIX + userId, json.writeValueAsString(awaited), AMOUNT_TTL);
	}

	@Override
	public Optional<AwaitedAmount> awaitedAmount(UUID userId) {
		return Optional.ofNullable(redis.opsForValue().get(AMOUNT_PREFIX + userId))
			.map(stored -> json.readValue(stored, AwaitedAmount.class));
	}

	@Override
	public void stopAwaitingAmount(UUID userId) {
		redis.delete(AMOUNT_PREFIX + userId);
	}
}
