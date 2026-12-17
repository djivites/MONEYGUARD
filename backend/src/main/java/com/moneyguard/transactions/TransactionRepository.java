package com.moneyguard.transactions;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

	List<Transaction> findBySourceMessage_Id(Long sourceMessageId);

	long countByUser_Id(UUID userId);

	/** Ownership-checked lookup: returns empty if the transaction belongs to someone else. */
	@EntityGraph(attributePaths = "category")
	Optional<Transaction> findByIdAndUser_Id(UUID id, UUID userId);

	@EntityGraph(attributePaths = "category")
	Optional<Transaction> findFirstByUser_IdOrderByCreatedAtDesc(UUID userId);
}
