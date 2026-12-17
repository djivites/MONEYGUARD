package com.moneyguard.users;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Erases a user. Chat links, expenses, overrides, stored messages and audit entries go with the
 * user through ON DELETE CASCADE, so nothing is left that points back to the person. Unconfirmed
 * drafts in Redis carry only the old user id and expire within 24 hours.
 */
@Service
public class AccountDeletionService {

	private final UserRepository users;

	public AccountDeletionService(UserRepository users) {
		this.users = users;
	}

	@Transactional
	public void deleteEverything(UUID userId) {
		users.findById(userId).ifPresent(users::delete);
	}
}
