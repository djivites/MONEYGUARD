package com.moneyguard.conversation;

import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.moneyguard.audit.AuditService;
import com.moneyguard.messaging.MessagingChannel;
import com.moneyguard.speech.SpeechToText;
import com.moneyguard.speech.SpeechToText.Transcript;

/**
 * Fetches a voice note and turns it into text (FR-4). The recording is held in memory only for
 * the call and is never stored; the audit log gets the language and length, not the words.
 */
@Component
class VoiceNotes {

	static final String AGENT = "speech";

	/** An amount in digits, or in words followed by "rupees" in English or Hindi script. */
	private static final Pattern HAS_AMOUNT = Pattern.compile("\\d|rupee|rupay|रुप", Pattern.CASE_INSENSITIVE);

	record AuditView(String language, int characters, long millis) {
	}

	private final MessagingChannel channel;
	private final SpeechToText speech;
	private final AuditService audit;

	VoiceNotes(MessagingChannel channel, SpeechToText speech, AuditService audit) {
		this.channel = channel;
		this.speech = speech;
		this.audit = audit;
	}

	/** Returns what was said, or empty when nothing could be understood. */
	Optional<String> listen(UUID userId, long messageId, String mediaId) {
		long start = System.nanoTime();
		Transcript heard = speech.transcribe(channel.downloadMedia(mediaId));
		String text = tidy(heard.text());
		audit.record(userId, AGENT, "message:" + messageId,
				new AuditView(heard.language(), text.length(), (System.nanoTime() - start) / 1_000_000), null);
		return text.isEmpty() ? Optional.empty() : Optional.of(text);
	}

	/**
	 * The transcriber guesses punctuation from the tone of voice and may end "dinner 450" with a
	 * question mark, which the router would take for a question. With an amount in it, the mark is
	 * dropped; real questions are still recognized by their words ("how much", "kitna").
	 */
	static String tidy(String text) {
		String t = text == null ? "" : text.trim().replaceAll("[\\s।.]+$", "");
		return HAS_AMOUNT.matcher(t).find() ? t.replaceAll("[\\s?।.]+$", "") : t;
	}
}
