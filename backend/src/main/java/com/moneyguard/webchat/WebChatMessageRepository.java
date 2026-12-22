package com.moneyguard.webchat;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface WebChatMessageRepository extends JpaRepository<WebChatMessage, Long> {

	/** Newest first. */
	List<WebChatMessage> findTop60ByUser_IdOrderByIdDesc(UUID userId);

	Optional<WebChatMessage> findByIdAndUser_Id(Long id, UUID userId);

	@Transactional
	@Modifying
	@Query("delete from WebChatMessage m where m.user.id = ?1 and m.createdAt < ?2")
	int deleteOlder(UUID userId, Instant before);
}
