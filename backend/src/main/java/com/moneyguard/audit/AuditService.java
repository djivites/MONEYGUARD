package com.moneyguard.audit;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.moneyguard.users.UserRepository;

import tools.jackson.databind.json.JsonMapper;

/**
 * Records every agent decision in {@code audit_log} (PRD section 7 guardrails), so any saved
 * expense can be traced back to what the agent saw and decided.
 */
@Service
public class AuditService {

	private final AuditLogRepository logs;
	private final UserRepository users;
	private final JsonMapper json;

	public AuditService(AuditLogRepository logs, UserRepository users, JsonMapper json) {
		this.logs = logs;
		this.users = users;
		this.json = json;
	}

	/**
	 * @param inputRef   what the agent worked on, as a reference such as "message:42"
	 * @param output     the decision; stored as JSON
	 * @param confidence 0..1, or null when not applicable
	 */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record(UUID userId, String agent, String inputRef, Object output, Double confidence) {
		BigDecimal score = confidence == null ? null
				: BigDecimal.valueOf(Math.max(0, Math.min(1, confidence))).setScale(2, RoundingMode.HALF_UP);
		logs.save(new AuditLog(userId == null ? null : users.getReferenceById(userId), agent, inputRef,
				json.writeValueAsString(output), score));
	}
}
