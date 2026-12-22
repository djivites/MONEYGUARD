package com.moneyguard.webchat;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import com.moneyguard.messaging.ChannelType;
import com.moneyguard.messaging.MediaFile;
import com.moneyguard.messaging.MessagingChannel;
import com.moneyguard.messaging.ReplyButton;

/**
 * The channel every part of MoneyGuard talks through. Replies to the website chat go to
 * {@link WebChat}; everything else goes to the chat app in use (Telegram, or the console in
 * development), so the agents never need to know where a message came from.
 */
@Component
@Primary
class RoutingMessagingChannel implements MessagingChannel {

	private static final Logger log = LoggerFactory.getLogger(RoutingMessagingChannel.class);

	private final ObjectProvider<MessagingChannel> channels;
	private final WebChat web;
	private volatile MessagingChannel app;

	RoutingMessagingChannel(ObjectProvider<MessagingChannel> channels, WebChat web) {
		this.channels = channels;
		this.web = web;
	}

	/** The chat app's own channel: the first other channel by {@code @Order}. */
	private MessagingChannel app() {
		MessagingChannel found = app;
		if (found == null) {
			found = channels.orderedStream().filter(c -> c != this).findFirst()
				.orElseThrow(() -> new IllegalStateException("No chat channel is configured"));
			app = found;
		}
		return found;
	}

	/** The chat app's type: the website chat is never the one weekly summaries go to. */
	@Override
	public ChannelType type() {
		return app().type();
	}

	@Override
	public String send(String recipientId, String text, List<List<ReplyButton>> buttonRows) {
		return WebChat.isWeb(recipientId) ? web.send(recipientId, text, buttonRows)
				: app().send(recipientId, text, buttonRows);
	}

	@Override
	public void edit(String recipientId, String messageRef, String text, List<List<ReplyButton>> buttonRows) {
		boolean toWeb = WebChat.isWeb(recipientId);
		if (toWeb != WebChat.isWebRef(messageRef)) {
			// e.g. "✏️ Amount" tapped in Telegram and answered on the website: the old question stays as it was.
			log.debug("Not editing a message of the other chat");
			return;
		}
		if (toWeb) {
			web.edit(recipientId, messageRef, text, buttonRows);
		}
		else {
			app().edit(recipientId, messageRef, text, buttonRows);
		}
	}

	@Override
	public void acknowledge(String interactionId, String toast) {
		if (WebChat.isWeb(interactionId)) {
			web.acknowledge(interactionId, toast);
		}
		else {
			app().acknowledge(interactionId, toast);
		}
	}

	@Override
	public MediaFile downloadMedia(String mediaId) {
		return WebChat.isWeb(mediaId) ? web.downloadMedia(mediaId) : app().downloadMedia(mediaId);
	}
}
