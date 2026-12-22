package com.moneyguard.live;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.test.context.TestPropertySource;

import com.moneyguard.ai.LlmProvider;
import com.moneyguard.ai.SpringAiLlmProvider;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.friends.FriendLedger;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.ChatLinkRepository;

/**
 * Sends the friends examples through the whole bot with the real model, taps buttons like a user,
 * and prints the conversation. Not an exact check: read the transcript. Uses many Groq requests.
 */
@LiveTest
@TestPropertySource(properties = "moneyguard.processing.async=false")
class FriendsTourLiveTest {

	static final AtomicInteger REQUESTS = new AtomicInteger();

	@TestConfiguration
	static class Setup {

		@Bean
		@Order(Ordered.HIGHEST_PRECEDENCE)
		RecordingChannel tourChannel() {
			return new RecordingChannel();
		}

		@Bean
		@Primary
		LlmProvider counting(SpringAiLlmProvider real) {
			return new LlmProvider() {
				@Override
				public String complete(String system, String user) {
					REQUESTS.incrementAndGet();
					return real.complete(system, user);
				}

				@Override
				public <T> T completeStructured(String system, String user, Class<T> type) {
					REQUESTS.incrementAndGet();
					return real.completeStructured(system, user, type);
				}
			};
		}
	}

	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired FriendLedger ledger;
	@Autowired TransactionRepository transactions;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;

	private String chat;
	private int seen;

	@Test
	void tour() {
		chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "hi"));
		seen = channel.sent.size();

		say("kevin paid 30 for cab");
		say("coffee with Kevin 120");
		tapChoice("s");
		say("i paid 60 for cab to kevin");
		tapChoice("f");
		say("dinner 600 with Kevin and Priya");
		tapChoice("s");
		say("movie 900 split with Kevin and Priya");
		say("pizza 1000 split 4 ways with Kevin");
		say("who owes me?");

		UUID user = links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow()
			.getUser().getId();
		System.out.println("TOUR expenses saved: " + transactions.countByUser_Id(user));
		ledger.balances(user).forEach(b -> System.out.println("TOUR balance " + b.name() + " " + b.amount()));
		System.out.println("TOUR groq requests: " + REQUESTS.get());
	}

	private void say(String text) {
		System.out.println("TOUR >> " + text);
		ingest.ingest(Messages.text(chat, text));
		print();
	}

	private void tapChoice(String choice) {
		RecordingChannel.Sent question = channel.last();
		String id = "k:" + choice;
		if (!question.buttonIds().contains(id)) {
			System.out.println("TOUR (no question to answer, so no tap)");
			return;
		}
		String title = question.buttonTitles().get(question.buttonIds().indexOf(id));
		System.out.println("TOUR >> [tap " + title + "]");
		ingest.ingest(Messages.tap(chat, id, question.ref()));
		print();
	}

	private void print() {
		List<RecordingChannel.Sent> all = channel.sent;
		for (int i = seen; i < all.size(); i++) {
			RecordingChannel.Sent s = all.get(i);
			System.out.println("TOUR << " + s.text().replace("\n", "\nTOUR    ")
					+ (s.buttons().isEmpty() ? "" : "\nTOUR    " + s.buttonTitles()));
		}
		seen = all.size();
	}
}
