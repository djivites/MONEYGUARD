package com.moneyguard.messaging;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.moneyguard.users.ChatLink;
import com.moneyguard.users.UserLinkService;

import tools.jackson.databind.json.JsonMapper;

/**
 * Entry point for every received chat message: de-duplicate by provider id (FR-13), link the
 * sender to an account (FR-8), store the message durably (encrypted), then process it in the
 * background. Returns quickly, so webhooks can answer within 2 seconds.
 */
@Service
public class MessageIngestService {

	public enum Result {
		ACCEPTED, DUPLICATE
	}

	private final InboundMessageRepository messages;
	private final UserLinkService userLinks;
	private final MessageDispatcher dispatcher;
	private final JsonMapper json;

	public MessageIngestService(InboundMessageRepository messages, UserLinkService userLinks,
			MessageDispatcher dispatcher, JsonMapper json) {
		this.messages = messages;
		this.userLinks = userLinks;
		this.dispatcher = dispatcher;
		this.json = json;
	}

	public Result ingest(IncomingMessage message) {
		if (messages.existsByChannelAndExternalMessageId(message.channel(), message.externalMessageId())) {
			return Result.DUPLICATE;
		}
		ChatLink link = userLinks.findOrCreate(message.channel(), message.senderId(), message.senderName(),
				message.languageCode());

		InboundMessage row = new InboundMessage(message.channel(), message.externalMessageId(), message.type(),
				message.receivedAt());
		row.setUser(link.getUser());
		row.setPayload(json.writeValueAsString(message));
		try {
			row = messages.saveAndFlush(row);
		}
		catch (DataIntegrityViolationException e) {
			return Result.DUPLICATE; // the same message arrived twice at the same moment
		}
		dispatcher.dispatch(row.getId());
		return Result.ACCEPTED;
	}
}
