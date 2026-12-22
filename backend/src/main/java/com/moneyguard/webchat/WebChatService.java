package com.moneyguard.webchat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.moneyguard.auth.RateLimiter;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.InboundMessageRepository;
import com.moneyguard.messaging.IncomingMessage;
import com.moneyguard.messaging.MediaFile;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.messaging.MessageStatus;
import com.moneyguard.messaging.MessageType;
import com.moneyguard.messaging.ReplyButton;
import com.moneyguard.users.User;
import com.moneyguard.users.UserLinkService;
import com.moneyguard.users.UserRepository;

/**
 * The chat on the website. What the user sends goes through {@link MessageIngestService}, exactly
 * like a Telegram message, so it is logged, answered and retried the same way; the answer comes
 * back through {@link WebChat}. The chat window asks {@link #history} for news.
 */
@Service
public class WebChatService {

	/** Each message may cost an AI call, so a runaway page or script can't use up the daily quota. */
	static final int MESSAGES_PER_WINDOW = 20;
	static final Duration WINDOW = Duration.ofMinutes(5);

	static final int MAX_TEXT = 1000;
	static final int MAX_PHOTO_BYTES = 10 * 1024 * 1024;
	static final int MAX_VOICE_BYTES = 2 * 1024 * 1024;

	private static final Set<String> PHOTO_TYPES = Set.of("image/jpeg", "image/png", "image/webp", "image/heic",
			"image/heif");
	private static final Set<String> VOICE_TYPES = Set.of("audio/webm", "audio/ogg", "audio/mp4", "audio/mpeg",
			"audio/wav", "audio/x-wav");

	/** One line of the chat as the website shows it. */
	public record Line(long id, boolean fromBot, String text, List<List<ReplyButton>> buttons, Instant at) {
	}

	/**
	 * @param lines   oldest first
	 * @param waiting true while MoneyGuard is still working on something the user sent
	 * @param note    a short note such as "Saved", shown once
	 */
	public record History(List<Line> lines, boolean waiting, String note) {
	}

	private final WebChatMessageRepository chat;
	private final WebChat web;
	private final WebChatScratch scratch;
	private final MessageIngestService ingest;
	private final InboundMessageRepository messages;
	private final UserLinkService links;
	private final UserRepository users;
	private final RateLimiter limiter;

	WebChatService(WebChatMessageRepository chat, WebChat web, WebChatScratch scratch, MessageIngestService ingest,
			InboundMessageRepository messages, UserLinkService links, UserRepository users, RateLimiter limiter) {
		this.chat = chat;
		this.web = web;
		this.scratch = scratch;
		this.ingest = ingest;
		this.messages = messages;
		this.links = links;
		this.users = users;
		this.limiter = limiter;
	}

	public History history(UUID userId) {
		List<Line> lines = chat.findTop60ByUser_IdOrderByIdDesc(userId).reversed().stream()
			.map(l -> new Line(l.getId(), l.isFromBot(), l.getText(), web.buttons(l), l.getCreatedAt()))
			.toList();
		boolean waiting = messages.existsByUser_IdAndChannelAndStatusIn(userId, ChannelType.WEB,
				List.of(MessageStatus.RECEIVED, MessageStatus.PROCESSING));
		return new History(lines, waiting, scratch.takeNote(userId).orElse(null));
	}

	public History sendText(UUID userId, String text) {
		countOne(userId);
		String said = text == null ? "" : text.strip();
		if (said.isEmpty() || said.length() > MAX_TEXT) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"Write a message of up to " + MAX_TEXT + " characters.");
		}
		return send(userId, said, MessageType.TEXT, said, null, null, null);
	}

	public History sendPhoto(UUID userId, byte[] bytes, String contentType, String caption) {
		countOne(userId);
		String type = baseType(contentType);
		if (!PHOTO_TYPES.contains(type)) {
			throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Send a JPG, PNG or WebP photo.");
		}
		if (bytes.length == 0 || bytes.length > MAX_PHOTO_BYTES) {
			throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "Photos can be up to 10 MB.");
		}
		String note = caption == null || caption.isBlank() ? null : caption.strip();
		if (note != null && note.length() > MAX_TEXT) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The caption is too long.");
		}
		String mediaId = upload(userId, new MediaFile(bytes, type));
		return send(userId, note == null ? "📷 Photo" : "📷 Photo: " + note, MessageType.IMAGE, note, mediaId, null,
				null);
	}

	public History sendVoice(UUID userId, byte[] bytes, String contentType, int seconds) {
		countOne(userId);
		String type = baseType(contentType);
		if (!VOICE_TYPES.contains(type)) {
			throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "That recording format won't work.");
		}
		if (bytes.length == 0 || bytes.length > MAX_VOICE_BYTES) {
			throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE, "That recording is too long.");
		}
		int length = Math.clamp(seconds, 1, 3600);
		String mediaId = upload(userId, new MediaFile(bytes, type));
		return send(userId, "🎤 Voice note, " + length + " s", MessageType.VOICE, null, mediaId, length, null);
	}

	/** A tap on one of the buttons under MoneyGuard's line {@code lineId}. */
	public History tap(UUID userId, long lineId, String buttonId) {
		countOne(userId);
		WebChatMessage line = chat.findByIdAndUser_Id(lineId, userId).filter(WebChatMessage::isFromBot)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That message is gone."));
		// Only ids MoneyGuard put there itself, as Telegram only ever returns its own buttons.
		boolean offered = web.buttons(line).stream().flatMap(List::stream)
			.anyMatch(b -> b.id().equals(buttonId));
		if (!offered) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "That button no longer works.");
		}
		var press = new IncomingMessage.ButtonPress(buttonId, WebChat.address(userId) + ":" + UUID.randomUUID(),
				WebChat.ref(lineId));
		return send(userId, null, MessageType.BUTTON_REPLY, null, null, null, press);
	}

	/** Shows the user's own line, then hands the message over, as if it had come from a chat app. */
	private History send(UUID userId, String shown, MessageType type, String text, String mediaId, Integer seconds,
			IncomingMessage.ButtonPress press) {
		User user = users.findById(userId).orElseThrow();
		String address = WebChat.address(userId);
		links.linkWebsite(userId, address);
		if (shown != null) {
			chat.save(new WebChatMessage(user, false, shown, null));
		}
		ingest.ingest(new IncomingMessage(ChannelType.WEB, UUID.randomUUID().toString(), address, user.getName(),
				user.getLanguage(), type, text, mediaId, seconds, press, Instant.now()));
		return history(userId);
	}

	private void countOne(UUID userId) {
		if (!limiter.tryUse("web-chat:" + userId, MESSAGES_PER_WINDOW, WINDOW)) {
			throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
					"That's a lot of messages at once. Wait a few minutes and try again.");
		}
	}

	private String upload(UUID userId, MediaFile file) {
		String mediaId = WebChat.address(userId) + ":" + UUID.randomUUID();
		scratch.putMedia(mediaId, file);
		return mediaId;
	}

	/** "audio/webm;codecs=opus" → "audio/webm". */
	static String baseType(String contentType) {
		if (contentType == null) {
			return "";
		}
		int end = contentType.indexOf(';');
		return (end < 0 ? contentType : contentType.substring(0, end)).strip().toLowerCase(Locale.ROOT);
	}
}
