package com.moneyguard.telegram;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.moneyguard.telegram.TelegramApi.InlineButton;
import com.moneyguard.telegram.TelegramApi.Update;

class TelegramClientTest {

	private static final String TOKEN = "123456:SECRET-TOKEN";
	private static final String BASE = "https://api.telegram.test";

	private MockRestServiceServer server;
	private TelegramClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		client = new TelegramClient(builder, BASE, TOKEN);
	}

	@Test
	void sendsMessageWithButtonsAndReturnsItsId() {
		server.expect(requestTo(BASE + "/bot" + TOKEN + "/sendMessage"))
			.andExpect(method(HttpMethod.POST))
			.andExpect(content().json("""
					{"chat_id": 42, "text": "Saved",
					 "reply_markup": {"inline_keyboard": [[{"text": "Undo", "callback_data": "u:1"}]]}}"""))
			.andRespond(withSuccess("""
					{"ok": true, "result": {"message_id": 777, "chat": {"id": 42}, "date": 0}}""",
					MediaType.APPLICATION_JSON));

		long id = client.sendMessage(42, "Saved", List.of(List.of(new InlineButton("Undo", "u:1"))));

		assertThat(id).isEqualTo(777);
		server.verify();
	}

	@Test
	void parsesTextMessagesAndButtonTaps() {
		server.expect(requestTo(BASE + "/bot" + TOKEN + "/getUpdates"))
			.andRespond(withSuccess("""
					{"ok": true, "result": [
					  {"update_id": 10, "message": {"message_id": 5, "date": 1765900000,
					    "chat": {"id": 42, "type": "private"},
					    "from": {"id": 42, "is_bot": false, "first_name": "Asha", "language_code": "hi"},
					    "text": "spent 250 on lunch"}},
					  {"update_id": 11, "callback_query": {"id": "cb-1", "data": "u:abc",
					    "from": {"id": 42, "is_bot": false, "first_name": "Asha"},
					    "message": {"message_id": 6, "date": 0, "chat": {"id": 42}}}}
					]}""", MediaType.APPLICATION_JSON));

		List<Update> updates = client.getUpdates(0);

		assertThat(updates).hasSize(2);
		assertThat(updates.get(0).message().text()).isEqualTo("spent 250 on lunch");
		assertThat(updates.get(0).message().from().languageCode()).isEqualTo("hi");
		assertThat(updates.get(1).callbackQuery().data()).isEqualTo("u:abc");
		assertThat(updates.get(1).callbackQuery().message().messageId()).isEqualTo(6);
	}

	@Test
	void editingAMessageToWhatItAlreadySaysIsFine() {
		String url = BASE + "/bot" + TOKEN + "/editMessageText";
		server.expect(requestTo(url)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
			.body("{\"ok\":false,\"description\":\"Bad Request: message is not modified: same content\"}"));
		server.expect(requestTo(url)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
			.body("{\"ok\":false,\"description\":\"Bad Request: message to edit not found\"}"));

		client.editMessage(42, 7, "same", List.of());
		assertThatThrownBy(() -> client.editMessage(42, 7, "gone", List.of())).hasMessageContaining("not found");
	}

	@Test
	void errorsNeverContainTheToken() {
		server.expect(requestTo(BASE + "/bot" + TOKEN + "/sendMessage"))
			.andRespond(withStatus(HttpStatus.BAD_REQUEST).contentType(MediaType.APPLICATION_JSON)
				.body("{\"ok\": false, \"description\": \"Bad Request: chat not found\"}"));

		assertThatThrownBy(() -> client.sendMessage(1, "hi", null))
			.isInstanceOf(TelegramApiException.class)
			.hasMessageContaining("chat not found")
			.hasMessageNotContaining(TOKEN);
	}

	@Test
	void refusesToStartWithoutAToken() {
		assertThatThrownBy(() -> new TelegramClient(RestClient.builder(), BASE, " "))
			.isInstanceOf(IllegalStateException.class);
	}
}
