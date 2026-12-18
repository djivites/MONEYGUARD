package com.moneyguard.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.moneyguard.IntegrationTest;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.InMemoryAuthStores;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;
import com.moneyguard.users.AccountDeletionService;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

import jakarta.servlet.http.Cookie;

/** From "login" in the chat to a working website session. */
@IntegrationTest
@AutoConfigureMockMvc
class LoginIntegrationTest {

	private static final Pattern CODE = Pattern.compile("[A-Z2-9]{4}-[A-Z2-9]{4}");

	@Autowired MockMvc mvc;
	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired InMemoryAuthStores stores;
	@Autowired SessionTokens tokens;
	@Autowired UserRepository users;
	@Autowired AccountDeletionService deletion;

	private final String chat = Messages.newChatId();

	@BeforeEach
	void setUp() {
		stores.clear();
	}

	@Test
	void codeFromTheBotOpensASession() throws Exception {
		String code = codeFromBot();
		assertThat(stores.codes.toString()).doesNotContain(code.replace("-", ""));

		Cookie session = login(code.toLowerCase().replace("-", " ")).andExpect(status().isNoContent())
			.andExpect(cookie().httpOnly(SessionCookie.NAME, true))
			.andExpect(cookie().secure(SessionCookie.NAME, true))
			.andExpect(cookie().attribute(SessionCookie.NAME, "SameSite", "Strict"))
			.andReturn().getResponse().getCookie(SessionCookie.NAME);

		mvc.perform(get("/api/me").cookie(session)).andExpect(status().isOk())
			.andExpect(jsonPath("$.today").isNotEmpty());
	}

	@Test
	void aCodeWorksOnlyOnce() throws Exception {
		String code = codeFromBot();
		login(code).andExpect(status().isNoContent());
		login(code).andExpect(status().isUnauthorized());
	}

	@Test
	void wrongCodesAreRefusedAndThenBlocked() throws Exception {
		for (int i = 0; i < AuthController.ATTEMPTS_PER_WINDOW; i++) {
			login("AAAA-AAAA").andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.detail").value("Wrong or expired code."));
		}
		login(codeFromBot()).andExpect(status().isTooManyRequests());
	}

	@Test
	void emptyCodeIsABadRequest() throws Exception {
		login("").andExpect(status().isBadRequest());
	}

	@Test
	void theBotLimitsHowManyCodesItSends() {
		for (int i = 0; i < LoginCodeService.CODES_PER_WINDOW; i++) {
			codeFromBot();
		}
		ingest.ingest(Messages.text(chat, "login"));
		assertThat(channel.last().text()).contains("15 minutes").doesNotContainPattern(CODE);
	}

	@Test
	void forgedExpiredAndMissingTokensAreRefused() throws Exception {
		UUID user = users.save(new User()).getId();
		String otherKey = new SessionTokens(new AuthProperties("x".repeat(40), Duration.ofDays(7), true, ""))
			.create(user);
		String expired = tokens.create(user, Instant.now().minus(Duration.ofDays(8)));

		mvc.perform(get("/api/me").cookie(session(tokens.create(user)))).andExpect(status().isOk());
		mvc.perform(get("/api/me")).andExpect(status().isUnauthorized());
		for (String bad : new String[] { otherKey, expired, "not-a-token", "" }) {
			mvc.perform(get("/api/me").cookie(session(bad))).andExpect(status().isUnauthorized());
		}
	}

	@Test
	void aStaleCookieDoesNotBlockLoggingIn() throws Exception {
		mvc.perform(post("/api/auth/login").cookie(session("stale")).contentType(MediaType.APPLICATION_JSON)
			.content("{\"code\":\"" + codeFromBot() + "\"}")).andExpect(status().isNoContent());
	}

	@Test
	void deletingTheAccountEndsTheSession() throws Exception {
		UUID user = users.save(new User()).getId();
		Cookie session = session(tokens.create(user));
		deletion.deleteEverything(user);
		mvc.perform(get("/api/me").cookie(session)).andExpect(status().isUnauthorized());
	}

	@Test
	void logoutClearsTheCookie() throws Exception {
		mvc.perform(post("/api/auth/logout")).andExpect(status().isNoContent())
			.andExpect(cookie().maxAge(SessionCookie.NAME, 0));
	}

	private String codeFromBot() {
		ingest.ingest(Messages.text(chat, "login"));
		Matcher m = CODE.matcher(channel.last().text());
		assertThat(m.find()).as(channel.last().text()).isTrue();
		return m.group();
	}

	private ResultActions login(String code) throws Exception {
		return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
			.content("{\"code\":\"" + code + "\"}"));
	}

	private static Cookie session(String token) {
		return new Cookie(SessionCookie.NAME, token);
	}
}
