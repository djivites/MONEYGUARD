package com.moneyguard.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.ExtractionAgent.LlmResult;
import com.moneyguard.agents.ExtractionAgent.LlmResult.Item;
import com.moneyguard.agents.QuestionAgent.LlmQuestion;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.testsupport.FakeSpeech;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.ChatLinkRepository;

/** A voice note is heard, quoted back and saved only after a tap. */
@IntegrationTest
class VoiceNoteIntegrationTest {

	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired FakeLlm llm;
	@Autowired FakeSpeech speech;
	@Autowired TransactionRepository transactions;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;
	@Autowired JdbcTemplate jdbc;

	private String chat;

	@BeforeEach
	void setUp() {
		llm.reset();
		speech.calls = 0;
		chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "hi"));
		channel.clear();
	}

	@Test
	void aSureExpenseIsStillConfirmedBeforeSaving() {
		extractionReturns(new Item(250.0, null, "Swiggy", null, "UPI", "Food delivery", 0.99));
		say("कल 250 का lunch किया Swiggy से?");

		RecordingChannel.Sent ask = channel.last();
		assertThat(ask.text()).isEqualTo("🎤 “कल 250 का lunch किया Swiggy से”\nSave ₹250 · Swiggy · Food delivery · UPI?");
		assertThat(transactions.countByUser_Id(userId())).isZero();

		ingest.ingest(Messages.tap(chat, ask.buttonIds().get(ask.buttonTitles().indexOf("✅ Save")), ask.ref()));
		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);
	}

	@Test
	void severalExpensesQuoteTheVoiceNoteOnce() {
		extractionReturns(new Item(80.0, null, "auto", null, null, null, 0.95),
				new Item(20.0, null, "tea", null, null, null, 0.95));
		say("auto 80, tea 20.");

		assertThat(channel.sent).hasSize(2);
		assertThat(channel.sent.get(0).text()).startsWith("🎤 “auto 80, tea 20”\nSave ₹80");
		assertThat(channel.sent.get(1).text()).startsWith("Save ₹20");
	}

	@Test
	void commandsAndQuestionsCanBeSpoken() {
		say("Undo.");
		assertThat(channel.last().text()).isEqualTo(Replies.NOTHING_TO_UNDO);
		assertThat(llm.calls).isEmpty();

		llm.answer(LlmQuestion.class, new LlmQuestion("TOTAL", null, null, null, null, null, null, null, null));
		say("इस महीने कितना खर्च हुआ?");
		assertThat(channel.last().text()).isEqualTo("🎤 “इस महीने कितना खर्च हुआ?”\nNo expenses since you started.");
	}

	@Test
	void longOrSilentNotesAreExplained() {
		ingest.ingest(Messages.voice(chat, 31));
		assertThat(channel.last().text()).isEqualTo(Replies.VOICE_TOO_LONG);
		assertThat(speech.calls).isZero();

		say(" ");
		assertThat(channel.last().text()).isEqualTo(Replies.VOICE_NOT_HEARD);
	}

	@Test
	void whenTheServiceIsDownTheNoteWaitsForARetry() {
		say(null);
		assertThat(channel.sent).isEmpty();
		assertThat(jdbc.queryForObject("select status from messages where user_id = ? order by id desc limit 1",
				String.class, userId())).isEqualTo("FAILED");
	}

	@Test
	void theAuditLogDoesNotKeepTheWords() {
		extractionReturns();
		say("secret surprise party 900");
		assertThat(jdbc.queryForObject("select output::text from audit_log where user_id = ? and agent = 'speech'",
				String.class, userId())).contains("hi-IN").doesNotContain("surprise");
	}

	@Test
	void tidyDropsGuessedPunctuationOnlyWhenThereIsAnAmount() {
		assertThat(VoiceNotes.tidy(" dinner मंगाया ₹450? ")).isEqualTo("dinner मंगाया ₹450");
		assertThat(VoiceNotes.tidy("चाय के 15 रुपये।")).isEqualTo("चाय के 15 रुपये");
		assertThat(VoiceNotes.tidy("Two hundred rupees on lunch?")).isEqualTo("Two hundred rupees on lunch");
		assertThat(VoiceNotes.tidy("What did I spend?")).isEqualTo("What did I spend?");
		assertThat(VoiceNotes.tidy(null)).isEmpty();
	}

	private void say(String words) {
		speech.hears = words;
		ingest.ingest(Messages.voice(chat, 4));
	}

	private void extractionReturns(Item... items) {
		llm.answer(LlmResult.class, new LlmResult(List.of(items)));
	}

	private UUID userId() {
		return links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow()
			.getUser().getId();
	}
}
