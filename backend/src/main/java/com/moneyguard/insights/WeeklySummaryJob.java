package com.moneyguard.insights;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.moneyguard.messaging.MessagingChannel;
import com.moneyguard.users.ChatLink;
import com.moneyguard.users.ChatLinkRepository;
import com.moneyguard.users.User;

/**
 * Sends last week's summary on Monday from 9 am in the user's own time zone. If the server was off,
 * it is still sent until Wednesday evening, and never at night. Each week is sent once.
 */
@Component
public class WeeklySummaryJob {

	static final String HOW_TO_STOP = "\nSend \"weekly off\" to stop these.";

	private static final int FIRST_HOUR = 9;
	private static final int LAST_HOUR = 20;

	private static final Logger log = LoggerFactory.getLogger(WeeklySummaryJob.class);

	private final ChatLinkRepository links;
	private final InsightRepository insights;
	private final WeeklySummary summary;
	private final MessagingChannel channel;

	WeeklySummaryJob(ChatLinkRepository links, InsightRepository insights, WeeklySummary summary,
			MessagingChannel channel) {
		this.links = links;
		this.insights = insights;
		this.summary = summary;
		this.channel = channel;
	}

	@Scheduled(cron = "${moneyguard.insights.weekly-check}")
	public void run() {
		run(Instant.now());
	}

	void run(Instant now) {
		// Only chats of the channel in use: the console channel must not mark Telegram users as told.
		for (ChatLink link : links.findByChannelOrderByIdAsc(channel.type())) {
			try {
				sendIfDue(link, now);
			}
			catch (RuntimeException e) {
				log.warn("Weekly summary for user {} failed, will try again: {}", link.getUser().getId(),
						e.getClass().getSimpleName());
			}
		}
	}

	private void sendIfDue(ChatLink link, Instant now) {
		User user = link.getUser();
		ZonedDateTime local = now.atZone(ZoneId.of(user.getTimezone()));
		if (!user.isWeeklySummary() || link.getChatId() == null || local.getDayOfWeek().getValue() > 3
				|| local.getHour() < FIRST_HOUR || local.getHour() > LAST_HOUR) {
			return;
		}
		LocalDate today = local.toLocalDate();
		LocalDate from = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusDays(7);
		Insight insight = insights
			.findByUser_IdAndKindAndPeriodStart(user.getId(), Insight.Kind.WEEKLY_SUMMARY, from)
			.or(() -> summary.write(user.getId(), from, today).map(text -> insights
				.save(new Insight(user, Insight.Kind.WEEKLY_SUMMARY, from, from.plusDays(6), text))))
			.orElse(null);
		if (insight == null || insight.getSentAt() != null) {
			return;
		}
		channel.send(link.getChatId(), insight.getText() + HOW_TO_STOP);
		insight.setSentAt(now);
		insights.save(insight);
	}
}
