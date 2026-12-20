package com.moneyguard.insights;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

import com.moneyguard.agents.SpendingQuestion;

/** Names a period in words and dates, so the user can see how a question was understood. */
final class Period {

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);
	private static final DateTimeFormatter DAY_AND_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
	private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);

	private Period() {
	}

	/** "this month (1–20 Dec)", "in November 2026", "yesterday", "from 3 Nov to 9 Dec". */
	static String name(LocalDate from, LocalDate to, LocalDate today) {
		if (from.equals(SpendingQuestion.EVER)) {
			return to.equals(today) ? "since you started" : "up to " + day(to, today);
		}
		if (from.equals(to)) {
			return from.equals(today) ? "today" : from.equals(today.minusDays(1)) ? "yesterday" : "on " + day(from, today);
		}
		if (from.getDayOfMonth() == 1 && to.equals(YearMonth.from(from).atEndOfMonth())
				&& !YearMonth.from(from).equals(YearMonth.from(today))) {
			return "in " + MONTH.format(from);
		}
		LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
		if (from.equals(monday) && to.equals(today)) {
			return "this week (" + range(from, to, today) + ")";
		}
		if (from.equals(monday.minusDays(7)) && to.equals(monday.minusDays(1))) {
			return "last week (" + range(from, to, today) + ")";
		}
		if (from.equals(today.withDayOfMonth(1))) {
			return "this month (" + range(from, to, today) + ")";
		}
		if (from.equals(today.withDayOfYear(1)) && to.equals(today)) {
			return "this year (" + range(from, to, today) + ")";
		}
		return "from " + day(from, today) + " to " + day(to, today);
	}

	/** "1–20 Dec" or "28 Nov – 4 Dec". */
	static String range(LocalDate from, LocalDate to, LocalDate today) {
		return YearMonth.from(from).equals(YearMonth.from(to)) ? from.getDayOfMonth() + "–" + day(to, today)
				: day(from, today) + " – " + day(to, today);
	}

	static String day(LocalDate date, LocalDate today) {
		return (date.getYear() == today.getYear() ? DAY : DAY_AND_YEAR).format(date);
	}
}
