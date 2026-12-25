package com.moneyguard.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * On the deployed server the built website is served from the same address as the API (so the
 * login cookie is sent). The website's own pages are drawn in the browser, so opening one of
 * them directly, or reloading it, gets the same index.html as "/".
 */
@Controller
class WebsiteRoutes {

	@GetMapping({ "/login", "/dashboard", "/privacy" })
	String page() {
		return "forward:/index.html";
	}
}
