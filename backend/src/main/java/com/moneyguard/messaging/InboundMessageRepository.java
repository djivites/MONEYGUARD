package com.moneyguard.messaging;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InboundMessageRepository extends JpaRepository<InboundMessage, Long> {

	boolean existsByChannelAndExternalMessageId(ChannelType channel, String externalMessageId);

	Optional<InboundMessage> findByChannelAndExternalMessageId(ChannelType channel, String externalMessageId);

	@EntityGraph(attributePaths = "user")
	Optional<InboundMessage> findWithUserById(Long id);

	/** Messages that were never finished: retry candidates. */
	List<InboundMessage> findTop50ByStatusInAndAttemptsLessThanAndReceivedAtBeforeOrderByReceivedAtAsc(
			Collection<MessageStatus> statuses, int maxAttempts, Instant receivedBefore);
}
