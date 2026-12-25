package com.moneyguard.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.moneyguard.ai.AiLimitReached;

import tools.jackson.databind.json.JsonMapper;

/**
 * Processes one stored message through the {@link MessageHandler}, recording the outcome.
 * A failure leaves the message for {@link MessageRetryJob}; after {@link #MAX_ATTEMPTS} the
 * user is asked to send it again and the stored content is dropped.
 */
@Service
public class MessageProcessor {

	public static final int MAX_ATTEMPTS = 3;

	static final String GAVE_UP_REPLY = "⚠️ Sorry, I couldn't process that message. Please send it again.";

	static final String DAILY_LIMIT_REPLY = "🌙 I've used up my free AI allowance for now, so I couldn't read that. "
			+ "Nothing was saved. Please send it again in a few hours.";

	private static final Logger log = LoggerFactory.getLogger(MessageProcessor.class);

	private final InboundMessageRepository messages;
	private final MessageHandler handler;
	private final MessagingChannel channel;
	private final JsonMapper json;
	private final TransactionTemplate tx;

	public MessageProcessor(InboundMessageRepository messages, MessageHandler handler, MessagingChannel channel,
			JsonMapper json, PlatformTransactionManager transactions) {
		this.messages = messages;
		this.handler = handler;
		this.channel = channel;
		this.json = json;
		this.tx = new TransactionTemplate(transactions);
	}

	public void process(long messageId) {
		InboundMessage row = tx.execute(status -> {
			InboundMessage m = messages.findWithUserById(messageId).orElse(null);
			if (m == null || m.getStatus() == MessageStatus.PROCESSED || m.getPayload() == null) {
				return null;
			}
			m.markProcessing();
			return messages.save(m);
		});
		if (row == null) {
			return;
		}

		IncomingMessage message = json.readValue(row.getPayload(), IncomingMessage.class);
		try {
			handler.handle(new MessageHandler.Context(messageId, row.getUser().getId(), message));
			update(messageId, InboundMessage::markProcessed);
		}
		catch (RuntimeException e) {
			String reason = e.getClass().getSimpleName() + ": " + e.getMessage();
			log.warn("Message {} failed on attempt {}: {}", messageId, row.getAttempts(), reason);
			boolean dailyLimit = AiLimitReached.isDaily(e); // retrying today would fail the same way
			boolean giveUp = dailyLimit || row.getAttempts() >= MAX_ATTEMPTS;
			update(messageId, m -> {
				m.markFailed(reason);
				if (giveUp) {
					m.abandon();
				}
			});
			if (giveUp) {
				tellUser(message, dailyLimit ? DAILY_LIMIT_REPLY : GAVE_UP_REPLY);
			}
		}
	}

	private void update(long messageId, java.util.function.Consumer<InboundMessage> change) {
		tx.executeWithoutResult(status -> messages.findById(messageId).ifPresent(m -> {
			change.accept(m);
			messages.save(m);
		}));
	}

	private void tellUser(IncomingMessage message, String reply) {
		try {
			channel.send(message.senderId(), reply);
		}
		catch (RuntimeException e) {
			log.warn("Could not tell the user about failed message: {}", e.getClass().getSimpleName());
		}
	}
}
