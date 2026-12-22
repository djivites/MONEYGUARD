package com.moneyguard.webchat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.ExtractionAgent.LlmResult;
import com.moneyguard.agents.ExtractionAgent.LlmResult.Item;
import com.moneyguard.auth.SessionCookie;
import com.moneyguard.auth.SessionTokens;
import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MessagingChannel;
import com.moneyguard.messaging.ReplyButton;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.testsupport.FakeSpeech;
import com.moneyguard.testsupport.FakeVision;
import com.moneyguard.testsupport.InMemoryPendingExpenseStore;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.ChatLinkRepository;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The chat on the website, through its API: the same bot as on Telegram, for a logged-in user. */
@IntegrationTest
@AutoConfigureMockMvc
class WebChatIntegrationTest {

	@Autowired MockMvc mvc;
	@Autowired JsonMapper json;
	@Autowired SessionTokens tokens;
	@Autowired UserRepository users;
	@Autowired TransactionRepository transactions;
	@Autowired ChatLinkRepository links;
	@Autowired IdentifierHasher hasher;
	@Autowired RecordingChannel telegram;
	@Autowired MessagingChannel channel;
	@Autowired FakeLlm llm;
	@Autowired FakeSpeech speech;
	@Autowired FakeVision vision;
	@Autowired InMemoryPendingExpenseStore drafts;

	private User me;
	private User stranger;

	@BeforeEach
	void setUp() {
		llm.reset();
		drafts.drafts.clear();
		telegram.clear();
		me = person();
		stranger = person();
	}

	@Test
	void anExpenseIsSavedToTheLoggedInUserAndAnsweredOnTheWebsite() throws Exception {
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(250.0, null, "lunch", null, null, null, 0.95))));
		long usersBefore = users.count();

		JsonNode chat = send(me, "lunch 250");

		assertThat(chat.get("lines")).hasSize(2);
		assertThat(chat.at("/lines/0/fromBot").asBoolean()).isFalse();
		assertThat(chat.at("/lines/0/text").asString()).isEqualTo("lunch 250");
		assertThat(chat.at("/lines/1/fromBot").asBoolean()).isTrue();
		assertThat(chat.at("/lines/1/text").asString()).contains("₹250");
		assertThat(titles(chat.at("/lines/1"))).containsExactly("↩️ Undo", "✏️ Category");
		assertThat(chat.get("waiting").asBoolean()).isFalse();

		assertThat(transactions.countByUser_Id(me.getId())).isEqualTo(1);
		assertThat(users.count()).as("no second account").isEqualTo(usersBefore);
		assertThat(links.findByChannelAndExternalIdHash(ChannelType.WEB, hasher.hash(WebChat.address(me.getId())))
			.orElseThrow().getUser().getId()).isEqualTo(me.getId());
		assertThat(telegram.sent).as("nothing goes to Telegram").isEmpty();
	}

	@Test
	void buttonsWorkAndTheirNoteIsShownOnce() throws Exception {
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(250.0, null, "lunch", null, null, null, 0.95))));
		JsonNode saved = send(me, "lunch 250").at("/lines/1");

		JsonNode chat = read(tap(me, saved.get("id").asLong(), saved.at("/buttons/0/0/id").asString())
			.andExpect(status().isOk()));

		assertThat(chat.at("/lines/1/text").asString()).startsWith("↩️ Removed ₹250");
		assertThat(chat.at("/lines/1/buttons")).isEmpty();
		assertThat(chat.get("note").asString()).isEqualTo("Removed");
		assertThat(history(me).get("note").isNull()).isTrue();
		assertThat(transactions.countByUser_Id(me.getId())).isZero();
	}

	@Test
	void onlyButtonsMoneyGuardOfferedCanBeTapped() throws Exception {
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(250.0, null, "lunch", null, null, null, 0.95))));
		long line = send(me, "lunch 250").at("/lines/1/id").asLong();
		long mine = history(me).at("/lines/0/id").asLong();

		tap(me, line, "d:yes").andExpect(status().isConflict());
		tap(me, mine, "d:yes").andExpect(status().isNotFound());
		tap(stranger, line, "d:yes").andExpect(status().isNotFound());
		assertThat(transactions.countByUser_Id(me.getId())).isEqualTo(1);
	}

	@Test
	void eachUserSeesOnlyTheirOwnChat() throws Exception {
		send(me, "hi");

		as(stranger, get("/api/chat")).andExpect(status().isOk()).andExpect(jsonPath("$.lines", hasSize(0)));
		mvc.perform(get("/api/chat")).andExpect(status().isUnauthorized());
	}

	@Test
	void loginIsNotOfferedToSomeoneAlreadyLoggedIn() throws Exception {
		JsonNode chat = send(me, "login");

		assertThat(chat.at("/lines/1/text").asString()).startsWith("🔑 You're already logged in");
	}

	@Test
	void voiceNotesAreHeardAndAlwaysConfirmed() throws Exception {
		speech.hears = "tea 20";
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(20.0, null, "tea", null, null, null, 0.95))));
		var file = new MockMultipartFile("file", "note.webm", "audio/webm;codecs=opus", new byte[] { 1, 2, 3 });

		JsonNode chat = read(as(me, multipart("/api/chat/voice").file(file).param("seconds", "4"))
			.andExpect(status().isOk()));

		assertThat(speech.mimeType).isEqualTo("audio/webm");
		assertThat(chat.at("/lines/0/text").asString()).isEqualTo("🎤 Voice note, 4 s");
		assertThat(chat.at("/lines/1/text").asString()).contains("tea 20");
		assertThat(titles(chat.at("/lines/1"))).contains("✅ Save", "❌ Cancel");
		assertThat(transactions.countByUser_Id(me.getId())).isZero();
	}

	@Test
	void photosReachTheReceiptReader() throws Exception {
		vision.sees = null;
		byte[] jpeg = { (byte) 0xFF, (byte) 0xD8, 9, 9 };

		JsonNode chat = read(as(me, multipart("/api/chat/photos")
			.file(new MockMultipartFile("file", "bill.jpg", "image/jpeg", jpeg)))
			.andExpect(status().isOk()));

		assertThat(vision.photo.bytes()).isEqualTo(jpeg);
		assertThat(vision.photo.mimeType()).isEqualTo("image/jpeg");
		assertThat(chat.at("/lines/0/text").asString()).isEqualTo("📷 Photo");
		assertThat(chat.at("/lines/1/fromBot").asBoolean()).isTrue();

		as(me, multipart("/api/chat/photos").file(new MockMultipartFile("file", "a.pdf", "application/pdf", jpeg)))
			.andExpect(status().isUnsupportedMediaType());
	}

	@Test
	void tooManyMessagesAreRefused() throws Exception {
		for (int i = 0; i < WebChatService.MESSAGES_PER_WINDOW; i++) {
			send(me, "hi");
		}
		as(me, post("/api/chat/messages").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"hi\"}"))
			.andExpect(status().isTooManyRequests());
	}

	@Test
	void deleteMyDataFromTheWebsiteErasesTheChatAndEndsTheSession() throws Exception {
		send(me, "hi");
		JsonNode ask = send(me, "delete my data").at("/lines/3");

		tap(me, ask.get("id").asLong(), ask.at("/buttons/0/0/id").asString()).andExpect(status().isOk());

		assertThat(users.existsById(me.getId())).isFalse();
		as(me, get("/api/chat")).andExpect(status().isUnauthorized());
	}

	@Test
	void anAnswerIsNeverMovedToTheOtherChat() {
		channel.edit("123456", "w5", "changed", List.of());
		channel.edit(WebChat.address(me.getId()), "5", "changed", List.of());

		assertThat(telegram.edited).isEmpty();
	}

	private User person() {
		User user = new User();
		user.setConsentAt(Instant.now()); // agreed on Telegram before ever logging in
		return users.save(user);
	}

	private JsonNode send(User user, String text) throws Exception {
		return read(as(user, post("/api/chat/messages").contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(new WebChatController.TextMessage(text)))).andExpect(status().isOk()));
	}

	private ResultActions tap(User user, long lineId, String buttonId) throws Exception {
		return as(user, post("/api/chat/taps").contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(new WebChatController.Tap(lineId, buttonId))));
	}

	private JsonNode history(User user) throws Exception {
		return read(as(user, get("/api/chat")).andExpect(status().isOk()));
	}

	private ResultActions as(User user, AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
		return mvc.perform(request.cookie(new Cookie(SessionCookie.NAME, tokens.create(user.getId()))));
	}

	private JsonNode read(ResultActions result) throws Exception {
		return json.readTree(result.andReturn().getResponse().getContentAsString());
	}

	private List<String> titles(JsonNode line) {
		return Arrays.stream(json.convertValue(line.get("buttons"), ReplyButton[][].class)).flatMap(Arrays::stream)
			.map(ReplyButton::title)
			.toList();
	}
}
