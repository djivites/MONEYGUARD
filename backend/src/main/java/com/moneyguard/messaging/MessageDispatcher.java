package com.moneyguard.messaging;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.stereotype.Component;

/**
 * Hands stored messages to {@link MessageProcessor}. By default each message is processed on
 * its own virtual thread, so receiving (webhook or polling) is never blocked by AI calls.
 * Tests set {@code moneyguard.processing.async=false} to process inline.
 */
@Component
public class MessageDispatcher {

	private final MessageProcessor processor;
	private final boolean async;
	private final SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("message-");

	public MessageDispatcher(MessageProcessor processor,
			@Value("${moneyguard.processing.async:true}") boolean async) {
		this.processor = processor;
		this.async = async;
		this.executor.setVirtualThreads(true);
	}

	public void dispatch(long messageId) {
		if (async) {
			executor.execute(() -> processor.process(messageId));
		}
		else {
			processor.process(messageId);
		}
	}
}
