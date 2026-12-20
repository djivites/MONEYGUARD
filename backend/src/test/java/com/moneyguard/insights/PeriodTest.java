package com.moneyguard.insights;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PeriodTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"2000-01-01 | 2026-12-20 | since you started",
			"2026-12-20 | 2026-12-20 | today",
			"2026-12-19 | 2026-12-19 | yesterday",
			"2026-12-05 | 2026-12-05 | on 5 Dec",
			"2026-12-14 | 2026-12-20 | this week (14–20 Dec)",
			"2026-12-07 | 2026-12-13 | last week (7–13 Dec)",
			"2026-12-01 | 2026-12-20 | this month (1–20 Dec)",
			"2026-11-01 | 2026-11-30 | in November 2026",
			"2026-01-01 | 2026-12-20 | this year (1 Jan – 20 Dec)",
			"2025-11-03 | 2026-02-09 | from 3 Nov 2025 to 9 Feb" })
	void namesThePeriod(LocalDate from, LocalDate to, String name) {
		assertThat(Period.name(from, to, LocalDate.of(2026, 12, 20))).isEqualTo(name);
	}
}
