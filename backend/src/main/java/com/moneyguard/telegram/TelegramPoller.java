package com.moneyguard.telegram;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.telegram.TelegramApi.Update;

/**
 * Fetches messages from Telegram by long polling: one request waits up to 30 seconds for new
 * updates. Used when running on a machine Telegram cannot reach (local development), so no
 * public URL or tunnel is needed. Only active in polling mode.
 */
@Component
@ConditionalOnExpression("'${moneyguard.messaging.channel:console}' == 'telegram' "
		+ "and '${moneyguard.telegram.mode:polling}' == 'polling'")
public class TelegramPoller implements SmartLifecycle {

	private static final Logger log = LoggerFactory.getLogger(TelegramPoller.class);
	private static final long BACKOFF_MILLIS = 5_000;

	private final TelegramClient client;
	private final MessageIngestService ingest;

	private volatile boolean running;
	private Thread thread;
	private long offset;

	public TelegramPoller(TelegramClient client, MessageIngestService ingest) {
		this.client = client;
		this.ingest = ingest;
	}

	@Override
	public void start() {
		running = true;
		thread = Thread.ofVirtual().name("telegram-poller").start(this::run);
	}

	@Override
	public void stop() {
		running = false;
		if (thread != null) {
			thread.interrupt();
		}
	}

	@Override
	public boolean isRunning() {
		return running;
	}

	private void run() {
		connect();
		while (running) {
			try {
				List<Update> updates = client.getUpdates(offset);
				for (Update update : updates) {
					offset = update.updateId() + 1;
					handle(update);
				}
			}
			catch (TelegramApiException e) {
				if (running) {
					log.warn("Telegram polling failed, retrying in 5 s: {}", e.getMessage());
					pause();
				}
			}
		}
	}

	private void connect() {
		while (running) {
			try {
				client.deleteWebhook();
				log.info("Telegram bot @{} connected (long polling)", client.getMe().username());
				return;
			}
			catch (TelegramApiException e) {
				log.warn("Could not reach Telegram, retrying in 5 s: {}", e.getMessage());
				pause();
			}
		}
	}

	private void handle(Update update) {
		try {
			TelegramUpdateMapper.toIncoming(update).ifPresent(ingest::ingest);
		}
		catch (RuntimeException e) {
			// The update is skipped by the offset; log without its content.
			log.error("Could not store Telegram update {}: {}", update.updateId(), e.getClass().getSimpleName(), e);
		}
	}

	private void pause() {
		try {
			Thread.sleep(BACKOFF_MILLIS);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			running = false;
		}
	}
}
