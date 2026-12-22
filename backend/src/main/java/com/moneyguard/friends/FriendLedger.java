package com.moneyguard.friends;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.moneyguard.transactions.TransactionRepository;
import com.moneyguard.users.UserRepository;

/**
 * Who owes whom between the user and each friend. Every amount here was either stated by the user
 * or worked out by {@link SplitMath}; balances are sums done by the database.
 */
@Service
public class FriendLedger {

	/** A friend and what they owe the user; negative when the user owes them. */
	public record Balance(long friendId, String name, BigDecimal amount) {

		public boolean even() {
			return amount.signum() == 0;
		}
	}

	/** A friend found by name; {@code isNew} when the name was not known before. */
	public record Found(Friend friend, boolean isNew) {
	}

	private final FriendRepository friends;
	private final FriendEntryRepository entries;
	private final UserRepository users;
	private final TransactionRepository transactions;

	FriendLedger(FriendRepository friends, FriendEntryRepository entries, UserRepository users,
			TransactionRepository transactions) {
		this.friends = friends;
		this.entries = entries;
		this.users = users;
		this.transactions = transactions;
	}

	/**
	 * The user's friend with this name, added if there is none. "rahul" finds "Rahul", and "Rahul"
	 * finds "Rahul Sharma" when he is the only friend whose name starts that way.
	 */
	@Transactional
	public Found friend(UUID userId, String name) {
		return find(userId, name).map(f -> new Found(f, false))
			.orElseGet(() -> new Found(friends.save(new Friend(users.getReferenceById(userId), name)), true));
	}

	@Transactional(readOnly = true)
	public Optional<Friend> find(UUID userId, String name) {
		List<Friend> mine = friends.findByUser_IdOrderByIdAsc(userId);
		String wanted = name.trim().toLowerCase(Locale.ROOT);
		Optional<Friend> exact = mine.stream().filter(f -> f.getName().equalsIgnoreCase(wanted)).findFirst();
		if (exact.isPresent()) {
			return exact;
		}
		List<Friend> starting = mine.stream()
			.filter(f -> f.getName().toLowerCase(Locale.ROOT).startsWith(wanted + " "))
			.toList();
		return starting.size() == 1 ? Optional.of(starting.getFirst()) : Optional.empty();
	}

	/**
	 * Writes one line per friend for a shared bill.
	 *
	 * @param owed          what each friend now owes the user (negative: what the user owes them)
	 * @param transactionId the user's share saved as an expense, or null when they had no share
	 * @return the group id of the lines, for Undo
	 */
	@Transactional
	public UUID recordBill(UUID userId, Map<Friend, BigDecimal> owed, UUID transactionId, String what,
			LocalDate date) {
		UUID group = UUID.randomUUID();
		owed.forEach((friend, amount) -> {
			if (amount.signum() != 0) {
				entries.save(new FriendEntry(users.getReferenceById(userId), friend,
						transactionId == null ? null : transactions.getReferenceById(transactionId), group,
						FriendEntry.Kind.SPLIT, amount, what, date));
			}
		});
		return group;
	}

	/** Money paid back: by the user to the friend ({@code byMe}), or by the friend to the user. */
	@Transactional
	public UUID settle(UUID userId, Friend friend, BigDecimal amount, boolean byMe, LocalDate date) {
		UUID group = UUID.randomUUID();
		entries.save(new FriendEntry(users.getReferenceById(userId), friend, null, group,
				FriendEntry.Kind.SETTLEMENT, byMe ? amount : amount.negate(), "Paid back", date));
		return group;
	}

	/** Removes what one message wrote; false when it is already gone. */
	@Transactional
	public boolean undo(UUID userId, UUID group) {
		List<FriendEntry> lines = entries.findByUser_IdAndGroupId(userId, group);
		entries.deleteAll(lines);
		return !lines.isEmpty();
	}

	@Transactional(readOnly = true)
	public BigDecimal balance(UUID userId, Friend friend) {
		return entries.balance(userId, friend.getId());
	}

	/** Every friend, the ones with the most at stake first and the even ones last. */
	@Transactional(readOnly = true)
	public List<Balance> balances(UUID userId) {
		Map<Long, BigDecimal> sums = entries.balances(userId).stream()
			.collect(Collectors.toMap(FriendEntryRepository.Balance::getFriendId,
					FriendEntryRepository.Balance::getBalance));
		return friends.findByUser_IdOrderByIdAsc(userId).stream()
			.map(f -> new Balance(f.getId(), f.getName(), sums.getOrDefault(f.getId(), BigDecimal.ZERO)))
			.sorted(Comparator.comparing((Balance b) -> b.amount().abs()).reversed())
			.toList();
	}

	@Transactional(readOnly = true)
	public List<FriendEntry> recent(UUID userId, long friendId) {
		return entries.findTop10ByUser_IdAndFriend_IdOrderByIdDesc(userId, friendId);
	}
}
