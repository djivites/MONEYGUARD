package com.moneyguard.telegram;

/** A Telegram Bot API call failed. The message never contains the bot token. */
public class TelegramApiException extends RuntimeException {

	public TelegramApiException(String message) {
		super(message);
	}
}
