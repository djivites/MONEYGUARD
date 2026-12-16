package com.moneyguard.transactions;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

	List<Transaction> findBySourceMessage_Id(Long sourceMessageId);

	long countByUser_Id(UUID userId);
}
