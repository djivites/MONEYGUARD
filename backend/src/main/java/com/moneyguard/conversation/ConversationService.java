package com.moneyguard.conversation;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.moneyguard.messaging.IncomingMessage;
import com.moneyguard.messaging.MessageHandler;
import com.moneyguard.messaging.MessagingChannel;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

/** Talks to the user: welcome and privacy notice on first contact, then handles each message. */
@Service
public class ConversationService implements MessageHandler {

	private final UserRepository users;
	private final MessagingChannel channel;

	public ConversationService(UserRepository users, MessagingChannel channel) {
		this.users = users;
		this.channel = channel;
	}

	@Override
	@Transactional
	public void handle(Context context) {
		IncomingMessage message = context.message();
		User user = users.findById(context.userId()).orElseThrow();

		if (user.getConsentAt() == null) {
			channel.send(message.senderId(), Replies.welcome(user.getName()));
			user.setConsentAt(Instant.now());
		}
		channel.send(message.senderId(), Replies.NOT_YET);
	}
}
