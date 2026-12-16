package com.moneyguard.messaging;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InboundMessageRepository extends JpaRepository<InboundMessage, Long> {

	boolean existsByChannelAndExternalMessageId(ChannelType channel, String externalMessageId);

	Optional<InboundMessage> findByChannelAndExternalMessageId(ChannelType channel, String externalMessageId);
}
