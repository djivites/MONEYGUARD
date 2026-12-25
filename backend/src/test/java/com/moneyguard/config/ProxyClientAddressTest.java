package com.moneyguard.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class ProxyClientAddressTest {

	private static final String SECRET = "vercel-secret";

	@Test
	void withTheSecretTheVisitorsAddressFromVercelIsUsed() throws Exception {
		MockHttpServletRequest request = fromVercel();
		request.addHeader(ProxyClientAddress.HEADER, SECRET);
		assertThat(remoteAddrSeenBy(new ProxyClientAddress(SECRET), request)).isEqualTo("203.0.113.7");
	}

	@Test
	void withoutOrWithAWrongSecretNothingChanges() throws Exception {
		assertThat(remoteAddrSeenBy(new ProxyClientAddress(SECRET), fromVercel())).isEqualTo("76.76.21.1");

		MockHttpServletRequest wrong = fromVercel();
		wrong.addHeader(ProxyClientAddress.HEADER, "guess");
		assertThat(remoteAddrSeenBy(new ProxyClientAddress(SECRET), wrong)).isEqualTo("76.76.21.1");

		MockHttpServletRequest noSecretSet = fromVercel();
		noSecretSet.addHeader(ProxyClientAddress.HEADER, "");
		assertThat(remoteAddrSeenBy(new ProxyClientAddress(""), noSecretSet)).isEqualTo("76.76.21.1");
	}

	@Test
	void onlyAnAddressIsAccepted() throws Exception {
		MockHttpServletRequest odd = new MockHttpServletRequest();
		odd.setRemoteAddr("76.76.21.1");
		odd.addHeader(ProxyClientAddress.HEADER, SECRET);
		odd.addHeader("X-Forwarded-For", "not an address");
		assertThat(remoteAddrSeenBy(new ProxyClientAddress(SECRET), odd)).isEqualTo("76.76.21.1");

		MockHttpServletRequest realIp = new MockHttpServletRequest();
		realIp.setRemoteAddr("76.76.21.1");
		realIp.addHeader(ProxyClientAddress.HEADER, SECRET);
		realIp.addHeader("X-Real-IP", "2001:db8::1");
		assertThat(remoteAddrSeenBy(new ProxyClientAddress(SECRET), realIp)).isEqualTo("2001:db8::1");
	}

	private static MockHttpServletRequest fromVercel() {
		MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/auth/login");
		request.setRemoteAddr("76.76.21.1"); // Vercel's connection
		request.addHeader("X-Forwarded-For", "203.0.113.7, 76.76.21.1");
		return request;
	}

	private static String remoteAddrSeenBy(ProxyClientAddress filter, MockHttpServletRequest request) throws Exception {
		MockFilterChain chain = new MockFilterChain();
		filter.doFilter(request, new MockHttpServletResponse(), chain);
		return chain.getRequest().getRemoteAddr();
	}
}
