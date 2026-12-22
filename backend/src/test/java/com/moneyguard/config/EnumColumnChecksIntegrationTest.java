package com.moneyguard.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.moneyguard.IntegrationTest;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

/** A database made before the website chat existed learns the new channel at startup. */
@IntegrationTest
class EnumColumnChecksIntegrationTest {

	@Autowired JdbcTemplate jdbc;
	@Autowired EnumColumnChecks checks;
	@Autowired UserRepository users;

	@Test
	void anOldListOfChannelsIsWidenedAndAFullOneIsLeftAlone() {
		jdbc.execute("alter table chat_links drop constraint chat_links_channel_check");
		jdbc.execute("alter table chat_links add constraint chat_links_channel_check"
				+ " check (channel in ('CONSOLE', 'TELEGRAM'))");
		assertThatThrownBy(() -> insertWebLink("before")).isInstanceOf(DataIntegrityViolationException.class);

		checks.widen();
		checks.widen();

		assertThat(definition()).contains("'WEB'");
		insertWebLink("after");
		assertThatThrownBy(() -> jdbc.update("update chat_links set channel = 'FAX' where external_id_hash = 'after'"))
			.as("still a check, not none").isInstanceOf(DataIntegrityViolationException.class);
		jdbc.update("delete from chat_links where external_id_hash = 'after'");
	}

	private String definition() {
		return jdbc.queryForObject("select pg_get_constraintdef(oid) from pg_constraint"
				+ " where conname = 'chat_links_channel_check'", String.class);
	}

	private void insertWebLink(String hash) {
		jdbc.update("insert into chat_links (user_id, channel, external_id_hash, created_at) values (?, 'WEB', ?, now())",
				users.save(new User()).getId(), hash);
	}
}
