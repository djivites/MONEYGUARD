package com.moneyguard.webchat;

import java.io.IOException;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.moneyguard.auth.CurrentUser;
import com.moneyguard.webchat.WebChatService.History;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** The logged-in user's chat with MoneyGuard on the website. Every answer is the chat so far. */
@RestController
class WebChatController {

	record TextMessage(@NotBlank @Size(max = WebChatService.MAX_TEXT) String text) {
	}

	record Tap(@NotNull Long lineId, @NotBlank @Size(max = 64) String buttonId) {
	}

	private final WebChatService chat;

	WebChatController(WebChatService chat) {
		this.chat = chat;
	}

	@GetMapping("/api/chat")
	History history(@CurrentUser UUID userId) {
		return chat.history(userId);
	}

	@PostMapping("/api/chat/messages")
	History text(@CurrentUser UUID userId, @Valid @RequestBody TextMessage message) {
		return chat.sendText(userId, message.text());
	}

	@PostMapping("/api/chat/photos")
	History photo(@CurrentUser UUID userId, @RequestPart MultipartFile file,
			@RequestParam(required = false) String caption) throws IOException {
		return chat.sendPhoto(userId, file.getBytes(), file.getContentType(), caption);
	}

	@PostMapping("/api/chat/voice")
	History voice(@CurrentUser UUID userId, @RequestPart MultipartFile file, @RequestParam int seconds)
			throws IOException {
		return chat.sendVoice(userId, file.getBytes(), file.getContentType(), seconds);
	}

	@PostMapping("/api/chat/taps")
	History tap(@CurrentUser UUID userId, @Valid @RequestBody Tap tap) {
		return chat.tap(userId, tap.lineId(), tap.buttonId());
	}
}
