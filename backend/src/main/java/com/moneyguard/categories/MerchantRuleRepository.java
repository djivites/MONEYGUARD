package com.moneyguard.categories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface MerchantRuleRepository extends JpaRepository<MerchantRule, Long> {

	List<MerchantRule> findAllByOrderByPriorityDesc();

	boolean existsByPattern(String pattern);
}
