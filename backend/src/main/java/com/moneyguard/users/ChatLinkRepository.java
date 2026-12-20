package com.moneyguard.users;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.moneyguard.messaging.ChannelType;

public interface ChatLinkRepository extends JpaRepository<ChatLink, Long> {

	@EntityGraph(attributePaths = "user")
	Optional<ChatLink> findByChannelAndExternalIdHash(ChannelType channel, String externalIdHash);

	@EntityGraph(attributePaths = "user")
	List<ChatLink> findByChannelOrderByIdAsc(ChannelType channel);

	long countByUser_Id(UUID userId);
}
