package com.moneyguard.budgets;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BudgetRepository extends JpaRepository<Budget, Long> {

	@EntityGraph(attributePaths = "category.parent")
	List<Budget> findByUser_IdOrderByIdAsc(UUID userId);
}
