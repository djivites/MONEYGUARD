package com.moneyguard.messaging;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Every minute, picks up messages that were not finished (crash, restart or a failed attempt)
 * and processes them again, so a received message is never lost.
 */
@Component
public class MessageRetryJob {

	/** Leave fresh messages alone: they may still be in progress. */
	static final Duration GRACE = Duration.ofMinutes(2);

	private static final Logger log = LoggerFactory.getLogger(MessageRetryJob.class);

	private final InboundMessageRepository messages;
	private final MessageDispatcher dispatcher;

	public MessageRetryJob(InboundMessageRepository messages, MessageDispatcher dispatcher) {
		this.messages = messages;
		this.dispatcher = dispatcher;
	}

	@Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
	public void retryUnfinished() {
		var candidates = messages.findTop50ByStatusInAndAttemptsLessThanAndReceivedAtBeforeOrderByReceivedAtAsc(
				EnumSet.of(MessageStatus.RECEIVED, MessageStatus.PROCESSING, MessageStatus.FAILED),
				MessageProcessor.MAX_ATTEMPTS, Instant.now().minus(GRACE));
		for (InboundMessage message : candidates) {
			if (message.getPayload() != null) {
				log.info("Retrying message {} (attempt {})", message.getId(), message.getAttempts() + 1);
				dispatcher.dispatch(message.getId());
			}
		}
	}
}
