package com.moneyguard.webchat;

import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import com.moneyguard.common.FieldEncryptor;
import com.moneyguard.messaging.MediaFile;

/** Keeps uploads and notes in Redis, encrypted, until they expire. */
@Component
class RedisWebChatScratch implements WebChatScratch {

	private static final String MEDIA = "mg:web-media:";
	private static final String NOTE = "mg:web-note:";

	private final StringRedisTemplate redis;
	private final FieldEncryptor encryptor;

	RedisWebChatScratch(StringRedisTemplate redis, FieldEncryptor encryptor) {
		this.redis = redis;
		this.encryptor = encryptor;
	}

	@Override
	public void putMedia(String mediaId, MediaFile file) {
		String packed = file.mimeType() + "\n" + Base64.getEncoder().encodeToString(file.bytes());
		redis.opsForValue().set(MEDIA + mediaId, encryptor.encrypt(packed), MEDIA_TTL);
	}

	@Override
	public Optional<MediaFile> media(String mediaId) {
		return Optional.ofNullable(redis.opsForValue().get(MEDIA + mediaId)).map(stored -> {
			String packed = encryptor.decrypt(stored);
			int split = packed.indexOf('\n');
			return new MediaFile(Base64.getDecoder().decode(packed.substring(split + 1)), packed.substring(0, split));
		});
	}

	@Override
	public void putNote(UUID userId, String note) {
		redis.opsForValue().set(NOTE + userId, note, NOTE_TTL);
	}

	@Override
	public Optional<String> takeNote(UUID userId) {
		return Optional.ofNullable(redis.opsForValue().getAndDelete(NOTE + userId));
	}
}
