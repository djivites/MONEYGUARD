package com.moneyguard.friends;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FriendEntryRepository extends JpaRepository<FriendEntry, Long> {

	/** What each friend owes the user (negative: what the user owes them). Friends with no lines are missing. */
	@Query("select e.friend.id as friendId, sum(e.amount) as balance from FriendEntry e"
			+ " where e.user.id = ?1 group by e.friend.id")
	List<Balance> balances(UUID userId);

	@Query("select coalesce(sum(e.amount), 0) from FriendEntry e where e.user.id = ?1 and e.friend.id = ?2")
	BigDecimal balance(UUID userId, Long friendId);

	List<FriendEntry> findTop10ByUser_IdAndFriend_IdOrderByIdDesc(UUID userId, Long friendId);

	Optional<FriendEntry> findByIdAndUser_Id(Long id, UUID userId);

	List<FriendEntry> findByUser_IdAndGroupId(UUID userId, UUID groupId);

	interface Balance {
		Long getFriendId();

		BigDecimal getBalance();
	}
}
