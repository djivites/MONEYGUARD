package com.moneyguard.webchat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.moneyguard.messaging.MediaFile;
import com.moneyguard.messaging.ReplyButton;
import com.moneyguard.users.UserRepository;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * The website's side of sending: MoneyGuard's replies are written to {@code web_chat_messages}
 * for the chat window to show. Addresses look like {@code web:<user id>} and message references
 * like {@code w<row id>}, so they can never be mistaken for a Telegram chat or message.
 */
@Component
public class WebChat {

	public static final String PREFIX = "web:";

	static final Duration KEEP_FOR = Duration.ofDays(30);

	private static final String REF = "w";
	private static final TypeReference<List<List<ReplyButton>>> ROWS = new TypeReference<>() {
	};

	private final WebChatMessageRepository lines;
	private final UserRepository users;
	private final WebChatScratch scratch;
	private final JsonMapper json;

	WebChat(WebChatMessageRepository lines, UserRepository users, WebChatScratch scratch, JsonMapper json) {
		this.lines = lines;
		this.users = users;
		this.scratch = scratch;
		this.json = json;
	}

	public static String address(UUID userId) {
		return PREFIX + userId;
	}

	/** True for addresses, button taps and uploads of the website chat. */
	public static boolean isWeb(String id) {
		return id != null && id.startsWith(PREFIX);
	}

	public static boolean isWebRef(String messageRef) {
		return messageRef != null && messageRef.startsWith(REF);
	}

	static String ref(long lineId) {
		return REF + lineId;
	}

	public String send(String recipientId, String text, List<List<ReplyButton>> buttonRows) {
		UUID userId = userOf(recipientId);
		if (!users.existsById(userId)) {
			return ref(0); // "delete my data" has just erased the account
		}
		WebChatMessage line = lines.save(new WebChatMessage(users.getReferenceById(userId), true, text,
				rows(buttonRows)));
		lines.deleteOlder(userId, Instant.now().minus(KEEP_FOR));
		return ref(line.getId());
	}

	public void edit(String recipientId, String messageRef, String text, List<List<ReplyButton>> buttonRows) {
		lineId(messageRef).flatMap(id -> lines.findByIdAndUser_Id(id, userOf(recipientId))).ifPresent(line -> {
			line.replace(text, rows(buttonRows));
			lines.save(line);
		});
	}

	public void acknowledge(String interactionId, String toast) {
		if (toast != null && !toast.isBlank()) {
			scratch.putNote(userOf(interactionId), toast);
		}
	}

	public MediaFile downloadMedia(String mediaId) {
		return scratch.media(mediaId)
			.orElseThrow(() -> new IllegalStateException("The upload has expired"));
	}

	List<List<ReplyButton>> buttons(WebChatMessage line) {
		return line.getButtons() == null ? List.of() : json.readValue(line.getButtons(), ROWS);
	}

	private String rows(List<List<ReplyButton>> buttonRows) {
		return buttonRows == null || buttonRows.isEmpty() ? null : json.writeValueAsString(buttonRows);
	}

	/** {@code web:<user id>}, optionally followed by {@code :<anything>}. */
	static UUID userOf(String id) {
		String rest = id.substring(PREFIX.length());
		int end = rest.indexOf(':');
		return UUID.fromString(end < 0 ? rest : rest.substring(0, end));
	}

	static Optional<Long> lineId(String messageRef) {
		if (!isWebRef(messageRef)) {
			return Optional.empty();
		}
		try {
			return Optional.of(Long.parseLong(messageRef.substring(REF.length())));
		}
		catch (NumberFormatException e) {
			return Optional.empty();
		}
	}
}
