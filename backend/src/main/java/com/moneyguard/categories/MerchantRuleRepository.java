package com.moneyguard.categories;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantRuleRepository extends JpaRepository<MerchantRule, Long> {

	@EntityGraph(attributePaths = "category")
	List<MerchantRule> findAllByOrderByPriorityDesc();

	boolean existsByPattern(String pattern);
}
