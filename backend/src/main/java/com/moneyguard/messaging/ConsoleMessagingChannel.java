package com.moneyguard.messaging;

import java.util.List;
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

	@Override
	public ChannelType type() {
		return ChannelType.CONSOLE;
	}

	@Override
	public void sendText(String recipientId, String text) {
		log.info("[console -> {}] {}", recipientId, text);
	}

	@Override
	public void sendButtons(String recipientId, String text, List<ReplyButton> buttons) {
		String labels = buttons.stream().map(b -> "[" + b.title() + "]").collect(Collectors.joining(" "));
		log.info("[console -> {}] {} {}", recipientId, text, labels);
	}

	@Override
	public MediaFile downloadMedia(String mediaId) {
		throw new UnsupportedOperationException("The console channel has no media");
	}
}
