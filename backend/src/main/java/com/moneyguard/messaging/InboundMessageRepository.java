package com.moneyguard.messaging;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InboundMessageRepository extends JpaRepository<InboundMessage, Long> {

	boolean existsByChannelAndExternalMessageId(ChannelType channel, String externalMessageId);

	Optional<InboundMessage> findByChannelAndExternalMessageId(ChannelType channel, String externalMessageId);

	@EntityGraph(attributePaths = "user")
	Optional<InboundMessage> findWithUserById(Long id);

	/** True while one of the user's messages from this channel is waiting or being worked on. */
	boolean existsByUser_IdAndChannelAndStatusIn(UUID userId, ChannelType channel, Collection<MessageStatus> statuses);

	/** Messages that were never finished: retry candidates. */
	List<InboundMessage> findTop50ByStatusInAndAttemptsLessThanAndReceivedAtBeforeOrderByReceivedAtAsc(
			Collection<MessageStatus> statuses, int maxAttempts, Instant receivedBefore);
}
