package com.moneyguard.users;

import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.moneyguard.common.IdentifierHasher;
import com.moneyguard.messaging.ChannelType;

/** Finds the user behind a chat, creating the account on the first message (FR-8). */
@Service
public class UserLinkService {

	private final ChatLinkRepository links;
	private final UserRepository users;
	private final IdentifierHasher hasher;
	private final TransactionTemplate newTransaction;

	public UserLinkService(ChatLinkRepository links, UserRepository users, IdentifierHasher hasher,
			PlatformTransactionManager transactions) {
		this.links = links;
		this.users = users;
		this.hasher = hasher;
		this.newTransaction = new TransactionTemplate(transactions);
		this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	public ChatLink findOrCreate(ChannelType channel, String chatId, String name, String languageCode) {
		String hash = hasher.hash(chatId);
		return links.findByChannelAndExternalIdHash(channel, hash)
			.orElseGet(() -> create(channel, hash, chatId, name, languageCode));
	}

	/**
	 * Links the website chat to a user who is already logged in, so its messages reach the same
	 * account as their Telegram chat instead of starting a new one.
	 */
	public ChatLink linkWebsite(UUID userId, String chatId) {
		String hash = hasher.hash(chatId);
		return links.findByChannelAndExternalIdHash(ChannelType.WEB, hash).orElseGet(() -> {
			try {
				return newTransaction.execute(status -> {
					ChatLink link = new ChatLink(users.getReferenceById(userId), ChannelType.WEB, hash, chatId);
					link.setVerifiedAt(Instant.now()); // the login session proves who this is
					return links.save(link);
				});
			}
			catch (DataIntegrityViolationException e) {
				return links.findByChannelAndExternalIdHash(ChannelType.WEB, hash).orElseThrow(() -> e);
			}
		});
	}

	private ChatLink create(ChannelType channel, String hash, String chatId, String name, String languageCode) {
		try {
			return newTransaction.execute(status -> {
				User user = new User();
				user.setName(name == null ? null : name.substring(0, Math.min(name.length(), 100)));
				user.setLanguage("hi".equalsIgnoreCase(languageCode) ? "hi" : "en");
				users.save(user);
				ChatLink link = new ChatLink(user, channel, hash, chatId);
				// The chat platform has already authenticated this chat.
				link.setVerifiedAt(Instant.now());
				return links.save(link);
			});
		}
		catch (DataIntegrityViolationException e) {
			// Two first messages raced; the other one created the account.
			return links.findByChannelAndExternalIdHash(channel, hash).orElseThrow(() -> e);
		}
	}
}
