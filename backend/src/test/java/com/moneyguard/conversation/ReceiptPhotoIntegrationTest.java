package com.moneyguard.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.ExtractionAgent.LlmResult;
import com.moneyguard.agents.ReceiptAgent.Kind;
import com.moneyguard.agents.ReceiptAgent.VisionResult;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.testsupport.FakeVision;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.ChatLinkRepository;

/** A photo of a bill becomes an expense after the user confirms it. */
@IntegrationTest
class ReceiptPhotoIntegrationTest {

	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired FakeLlm llm;
	@Autowired FakeVision vision;
	@Autowired TransactionRepository transactions;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;
	@Autowired JdbcTemplate jdbc;

	private String chat;

	@BeforeEach
	void setUp() {
		llm.reset();
		vision.sees = null;
		vision.down = false;
		chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "hi"));
		channel.clear();
	}

	@Test
	void aBillIsConfirmedThenSavedWithoutUsingTheTextModel() {
		vision.sees = bill(1018.25, "₹1,018.25", 0.98);
		ingest.ingest(Messages.photo(chat, null));

		RecordingChannel.Sent ask = channel.last();
		assertThat(ask.text())
			.isEqualTo("🧾 From your photo:\nSave ₹1,018.25 · Spice Route · Eating out · CARD · yesterday?");
		assertThat(transactions.countByUser_Id(userId())).isZero();

		ingest.ingest(Messages.tap(chat, ask.buttonIds().get(ask.buttonTitles().indexOf("✅ Save")), ask.ref()));
		assertThat(transactions.countByUser_Id(userId())).isEqualTo(1);
		assertThat(llm.calls).isEmpty();
	}

	@Test
	void aNumberThatDiffersFromThePrintedOneIsFlagged() {
		vision.sees = bill(1081.25, "₹1,018.25", 0.98);
		ingest.ingest(Messages.photo(chat, null));
		assertThat(channel.last().text()).startsWith(Replies.FROM_UNCLEAR_PHOTO + "Save ₹1,081.25");
	}

	@Test
	void aBillWithoutATotalIsNotGuessed() {
		vision.sees = bill(null, null, 0.9);
		ingest.ingest(Messages.photo(chat, null));
		assertThat(channel.last().text()).isEqualTo(Replies.PHOTO_WITHOUT_TOTAL);
	}

	@ParameterizedTest
	@EnumSource(value = Kind.class, names = "EXPENSE", mode = EnumSource.Mode.EXCLUDE)
	void otherPhotosAreExplainedAndNeverOfferedForSaving(Kind kind) {
		vision.sees = new VisionResult(kind, 500.0, "500", null, "Priya", null, "UPI", null, 0.99);
		ingest.ingest(Messages.photo(chat, null));
		assertThat(channel.sent).hasSize(1);
		assertThat(channel.last().buttons()).isEmpty();
	}

	@Test
	void theCaptionIsPassedOnAndUsedAloneWhenThePhotoIsNoBill() {
		llm.answer(LlmResult.class, new LlmResult(
				List.of(new LlmResult.Item(250.0, null, "lunch", null, null, "Eating out", 0.95))));
		ingest.ingest(Messages.photo(chat, "lunch 250"));
		assertThat(vision.request).endsWith("caption: lunch 250");
		assertThat(channel.last().text()).startsWith("✅ Saved ₹250 · Lunch");

		ingest.ingest(Messages.photo(chat, " "));
		assertThat(channel.last().text()).isEqualTo(Replies.PHOTO_NOT_READ);
	}

	@Test
	void whenTheServiceIsDownThePhotoWaitsForARetry() {
		vision.down = true;
		ingest.ingest(Messages.photo(chat, null));
		assertThat(channel.sent).isEmpty();
		assertThat(jdbc.queryForObject("select status from messages where user_id = ? order by id desc limit 1",
				String.class, userId())).isEqualTo("FAILED");
	}

	private static VisionResult bill(Double amount, String printed, double confidence) {
		String yesterday = LocalDate.now(ZoneId.of("Asia/Kolkata")).minusDays(1).toString();
		return new VisionResult(Kind.EXPENSE, amount, printed, "INR", "Spice Route", yesterday, "CARD", "Eating out",
				confidence);
	}

	private UUID userId() {
		return links.findByChannelAndExternalIdHash(ChannelType.TELEGRAM, hasher.hash(chat)).orElseThrow()
			.getUser().getId();
	}
}
