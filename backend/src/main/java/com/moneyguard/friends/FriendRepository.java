package com.moneyguard.friends;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface FriendRepository extends JpaRepository<Friend, Long> {

	List<Friend> findByUser_IdOrderByIdAsc(UUID userId);

	Optional<Friend> findByIdAndUser_Id(Long id, UUID userId);
}
