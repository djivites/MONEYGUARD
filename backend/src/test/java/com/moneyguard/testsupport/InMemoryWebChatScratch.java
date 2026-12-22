package com.moneyguard.testsupport;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.moneyguard.messaging.MediaFile;
import com.moneyguard.webchat.WebChatScratch;

/** Website uploads and notes for tests, so they do not need a Redis server. */
public class InMemoryWebChatScratch implements WebChatScratch {

	public final Map<String, MediaFile> media = new ConcurrentHashMap<>();
	public final Map<UUID, String> notes = new ConcurrentHashMap<>();

	@Override
	public void putMedia(String mediaId, MediaFile file) {
		media.put(mediaId, file);
	}

	@Override
	public Optional<MediaFile> media(String mediaId) {
		return Optional.ofNullable(media.get(mediaId));
	}

	@Override
	public void putNote(UUID userId, String note) {
		notes.put(userId, note);
	}

	@Override
	public Optional<String> takeNote(UUID userId) {
		return Optional.ofNullable(notes.remove(userId));
	}
}
