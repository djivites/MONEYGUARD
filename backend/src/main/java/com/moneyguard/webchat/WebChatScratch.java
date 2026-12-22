package com.moneyguard.webchat;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import com.moneyguard.messaging.MediaFile;

/**
 * Short-lived things of the website chat. A photo or voice note waits here until it has been read
 * (Telegram keeps its own files, the website has nowhere else to keep them), and a short note such
 * as "Saved" waits until the chat window next asks for news.
 */
public interface WebChatScratch {

	/** Long enough for every retry of a failed message, short enough that nothing piles up. */
	Duration MEDIA_TTL = Duration.ofHours(1);

	Duration NOTE_TTL = Duration.ofSeconds(30);

	void putMedia(String mediaId, MediaFile file);

	Optional<MediaFile> media(String mediaId);

	void putNote(UUID userId, String note);

	/** Returns the note once, then forgets it. */
	Optional<String> takeNote(UUID userId);
}
