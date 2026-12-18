package com.moneyguard.transactions;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface TransactionRepository extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

	record CurrencyTotal(String currency, BigDecimal total, long count) {
	}

	/** A top-level category with everything in its sub-categories; id and name are null if uncategorized. */
	record CategoryTotal(Long id, String name, BigDecimal total, long count) {
	}

	record MonthSum(int year, int month, BigDecimal total) {
	}

	List<Transaction> findBySourceMessage_Id(Long sourceMessageId);

	long countByUser_Id(UUID userId);

	/** Ownership-checked lookup: returns empty if the transaction belongs to someone else. */
	@EntityGraph(attributePaths = "category")
	Optional<Transaction> findByIdAndUser_Id(UUID id, UUID userId);

	@EntityGraph(attributePaths = "category")
	Optional<Transaction> findFirstByUser_IdOrderByCreatedAtDesc(UUID userId);

	@Override
	@EntityGraph(attributePaths = "category")
	Page<Transaction> findAll(Specification<Transaction> spec, Pageable page);

	@Query("""
			select coalesce(sum(t.amount), 0) from Transaction t
			where t.user.id = :userId and t.currency = :currency and t.txnDate between :from and :to""")
	BigDecimal total(UUID userId, String currency, LocalDate from, LocalDate to);

	@Query("""
			select new com.moneyguard.transactions.TransactionRepository$CurrencyTotal(
				t.currency, sum(t.amount), count(t))
			from Transaction t
			where t.user.id = :userId and t.txnDate between :from and :to
			group by t.currency order by t.currency""")
	List<CurrencyTotal> totalsByCurrency(UUID userId, LocalDate from, LocalDate to);

	@Query("""
			select new com.moneyguard.transactions.TransactionRepository$CategoryTotal(
				coalesce(p.id, c.id), coalesce(p.name, c.name), sum(t.amount), count(t))
			from Transaction t left join t.category c left join c.parent p
			where t.user.id = :userId and t.currency = :currency and t.txnDate between :from and :to
			group by coalesce(p.id, c.id), coalesce(p.name, c.name)
			order by sum(t.amount) desc, coalesce(p.name, c.name)""")
	List<CategoryTotal> totalsByCategory(UUID userId, String currency, LocalDate from, LocalDate to);

	@Query("""
			select new com.moneyguard.transactions.TransactionRepository$MonthSum(
				year(t.txnDate), month(t.txnDate), sum(t.amount))
			from Transaction t
			where t.user.id = :userId and t.currency = :currency and t.txnDate between :from and :to
			group by year(t.txnDate), month(t.txnDate)""")
	List<MonthSum> totalsByMonth(UUID userId, String currency, LocalDate from, LocalDate to);
}
