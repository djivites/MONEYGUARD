package com.moneyguard.messaging;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Development channel that writes outgoing messages to the log instead of sending them. */
@Component
@ConditionalOnProperty(name = "moneyguard.messaging.channel", havingValue = "console", matchIfMissing = true)
public class ConsoleMessagingChannel implements MessagingChannel {

	private static final Logger log = LoggerFactory.getLogger(ConsoleMessagingChannel.class);

	private final AtomicLong nextRef = new AtomicLong(1);

	@Override
	public ChannelType type() {
		return ChannelType.CONSOLE;
	}

	@Override
	public String send(String recipientId, String text, List<List<ReplyButton>> buttonRows) {
		String ref = String.valueOf(nextRef.getAndIncrement());
		log.info("[console -> {} #{}] {}{}", recipientId, ref, text, labels(buttonRows));
		return ref;
	}

	@Override
	public void edit(String recipientId, String messageRef, String text, List<List<ReplyButton>> buttonRows) {
		log.info("[console edit {} #{}] {}{}", recipientId, messageRef, text, labels(buttonRows));
	}

	@Override
	public void acknowledge(String interactionId, String toast) {
		log.info("[console ack {}] {}", interactionId, toast == null ? "" : toast);
	}

	@Override
	public MediaFile downloadMedia(String mediaId) {
		throw new UnsupportedOperationException("The console channel has no media");
	}

	private static String labels(List<List<ReplyButton>> rows) {
		if (rows == null || rows.isEmpty()) {
			return "";
		}
		return " " + rows.stream()
			.map(row -> row.stream().map(b -> "[" + b.title() + "]").collect(Collectors.joining(" ")))
			.collect(Collectors.joining(" / "));
	}
}
