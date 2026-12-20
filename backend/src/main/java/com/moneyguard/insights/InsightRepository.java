package com.moneyguard.insights;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface InsightRepository extends JpaRepository<Insight, Long> {

	Optional<Insight> findByUser_IdAndKindAndPeriodStart(UUID userId, Insight.Kind kind, LocalDate periodStart);
}
