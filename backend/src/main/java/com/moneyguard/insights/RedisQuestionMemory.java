package com.moneyguard.insights;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.moneyguard.agents.SpendingQuestion;
import com.moneyguard.common.FieldEncryptor;

import tools.jackson.databind.json.JsonMapper;

/** Keeps the last question in Redis, encrypted, expiring after {@link QuestionMemory#TTL}. */
@Component
public class RedisQuestionMemory implements QuestionMemory {

	private static final String PREFIX = "mg:question:";

	private final StringRedisTemplate redis;
	private final FieldEncryptor encryptor;
	private final JsonMapper json;

	public RedisQuestionMemory(StringRedisTemplate redis, FieldEncryptor encryptor, JsonMapper json) {
		this.redis = redis;
		this.encryptor = encryptor;
		this.json = json;
	}

	@Override
	public void remember(UUID userId, SpendingQuestion question) {
		redis.opsForValue().set(PREFIX + userId, encryptor.encrypt(json.writeValueAsString(question)), TTL);
	}

	@Override
	public Optional<SpendingQuestion> last(UUID userId) {
		return Optional.ofNullable(redis.opsForValue().get(PREFIX + userId))
			.map(stored -> json.readValue(encryptor.decrypt(stored), SpendingQuestion.class));
	}
}
