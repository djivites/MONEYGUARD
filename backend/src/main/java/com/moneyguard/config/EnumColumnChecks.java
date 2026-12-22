package com.moneyguard.config;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.moneyguard.messaging.ChannelType;

import jakarta.annotation.PostConstruct;
import jakarta.persistence.EntityManagerFactory;

/**
 * Keeps the allowed values of enum columns in step with the Java enums. Hibernate writes a CHECK
 * listing every value when it creates a table, but {@code ddl-auto: update} never widens that list
 * later, so a database made before {@link ChannelType#WEB} existed would refuse website chats.
 * The enum stays the only definition: the check is rebuilt from its values, and only when one is
 * missing. Runs after Hibernate has updated the schema and before the web server takes requests.
 */
@Component
class EnumColumnChecks {

	private record EnumColumn(String table, String column, Class<? extends Enum<?>> type) {
	}

	private static final List<EnumColumn> COLUMNS = List.of(
			new EnumColumn("chat_links", "channel", ChannelType.class),
			new EnumColumn("messages", "channel", ChannelType.class));

	private static final Logger log = LoggerFactory.getLogger(EnumColumnChecks.class);

	private final JdbcTemplate jdbc;
	private final TransactionTemplate tx;

	/** The factory is only asked for so that Hibernate's schema update has already run. */
	EnumColumnChecks(JdbcTemplate jdbc, PlatformTransactionManager transactions, EntityManagerFactory schemaReady) {
		this.jdbc = jdbc;
		this.tx = new TransactionTemplate(transactions);
	}

	@PostConstruct
	void widen() {
		COLUMNS.forEach(this::widen);
	}

	private void widen(EnumColumn c) {
		String name = c.table() + "_" + c.column() + "_check";
		List<String> current = jdbc.queryForList("""
				select pg_get_constraintdef(oid) from pg_constraint
				where conrelid = to_regclass(?) and conname = ? and contype = 'c'""", String.class, c.table(), name);
		List<String> values = Arrays.stream(c.type().getEnumConstants()).map(Enum::name).toList();
		if (current.isEmpty() || values.stream().allMatch(v -> current.getFirst().contains("'" + v + "'"))) {
			return; // no check at all, or it already allows every value
		}
		String allowed = values.stream().map(v -> "'" + v + "'").collect(Collectors.joining(", "));
		// Names come from the constants above and from enum constants, never from user input.
		tx.executeWithoutResult(status -> {
			jdbc.execute("alter table " + c.table() + " drop constraint " + name);
			jdbc.execute("alter table " + c.table() + " add constraint " + name + " check (" + c.column() + " in ("
					+ allowed + "))");
		});
		log.info("Allowed values of {}.{} are now {}", c.table(), c.column(), allowed);
	}
}
