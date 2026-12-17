package com.moneyguard.audit;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.IntegrationTest;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

@IntegrationTest
class AuditServiceIntegrationTest {

	@Autowired AuditService audit;
	@Autowired AuditLogRepository logs;
	@Autowired UserRepository users;

	@Test
	void recordsTheDecisionAsJson() {
		User user = users.save(new User());

		audit.record(user.getId(), "router", "message:7", Map.of("intent", "EXPENSE"), 0.934);

		AuditLog entry = logs.findAll().stream()
			.filter(l -> "message:7".equals(l.getInputRef())).findFirst().orElseThrow();
		assertThat(entry.getAgent()).isEqualTo("router");
		assertThat(entry.getOutput()).contains("\"intent\"", "EXPENSE");
		assertThat(entry.getConfidence()).isEqualByComparingTo(new BigDecimal("0.93"));
		assertThat(logs.countByUser_Id(user.getId())).isEqualTo(1);
	}
}
