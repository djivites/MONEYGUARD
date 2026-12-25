package com.moneyguard;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

	@Autowired MockMvc mvc;

	@Test
	void healthIsPublicAndUp() throws Exception {
		mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void apiNeedsAuthentication() throws Exception {
		mvc.perform(get("/api/transactions")).andExpect(status().isUnauthorized());
	}

	@Test
	void theWebsitesPagesArePublicAndAllGetItsIndexPage() throws Exception {
		for (String page : new String[] { "/login", "/dashboard", "/privacy" }) {
			mvc.perform(get(page)).andExpect(status().isOk()).andExpect(forwardedUrl("/index.html"));
		}
		mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
	}
}
