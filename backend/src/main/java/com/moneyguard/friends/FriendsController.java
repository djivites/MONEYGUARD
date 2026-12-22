package com.moneyguard.friends;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.moneyguard.auth.CurrentUser;
import com.moneyguard.users.UserRepository;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

/** The logged-in user's friends and what they owe, for the dashboard. Others' friends answer 404. */
@RestController
class FriendsController {

	/** @param balance what the friend owes the user; negative when the user owes them */
	record FriendRow(long id, String name, BigDecimal balance, List<Line> recent) {
	}

	/** @param amount the change to the balance: positive when the friend owes the user more */
	record Line(String what, BigDecimal amount, LocalDate date, FriendEntry.Kind kind) {
	}

	/** Money paid back. Who paid whom follows from the balance: whoever owes pays. */
	record Payment(@NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount) {
	}

	private final FriendLedger ledger;
	private final FriendRepository friends;
	private final UserRepository users;

	FriendsController(FriendLedger ledger, FriendRepository friends, UserRepository users) {
		this.ledger = ledger;
		this.friends = friends;
		this.users = users;
	}

	@GetMapping("/api/friends")
	List<FriendRow> list(@CurrentUser UUID userId) {
		return ledger.balances(userId).stream().map(b -> row(userId, b)).toList();
	}

	@PostMapping("/api/friends/{id}/payments")
	FriendRow pay(@CurrentUser UUID userId, @PathVariable long id, @Valid @RequestBody Payment payment) {
		Friend friend = friends.findByIdAndUser_Id(id, userId)
			.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "That friend is not in your list."));
		BigDecimal owed = ledger.balance(userId, friend);
		if (owed.signum() == 0) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "You and " + friend.getName() + " are already even.");
		}
		if (payment.amount().compareTo(owed.abs()) > 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
					"That's more than the " + owed.abs().stripTrailingZeros().toPlainString() + " owed.");
		}
		ZoneId zone = ZoneId.of(users.findById(userId).orElseThrow().getTimezone());
		ledger.settle(userId, friend, payment.amount(), owed.signum() < 0, LocalDate.now(zone));
		return row(userId, new FriendLedger.Balance(friend.getId(), friend.getName(), ledger.balance(userId, friend)));
	}

	private FriendRow row(UUID userId, FriendLedger.Balance b) {
		List<Line> recent = ledger.recent(userId, b.friendId()).stream()
			.map(e -> new Line(e.getWhat(), e.getAmount(), e.getDate(), e.getKind()))
			.toList();
		return new FriendRow(b.friendId(), b.name(), b.amount(), recent);
	}
}
