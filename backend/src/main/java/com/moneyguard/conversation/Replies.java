package com.moneyguard.conversation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.moneyguard.common.Money;
import com.moneyguard.speech.SpeechToText;
import com.moneyguard.transactions.PaymentMode;

/** The bot's wording, kept in one place so replies stay short and consistent (PRD NFR usability). */
final class Replies {

	private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH);

	private Replies() {
	}

	/** @param website the website's address; the full privacy page is at website + "/privacy" */
	static String welcome(String name, String website) {
		String hello = name == null || name.isBlank() ? "Hi!" : "Hi " + name + "!";
		return hello + " I'm MoneyGuard 👋\n"
				+ "Tell me what you spend, like \"spent 250 on lunch\" or \"auto 80, tea 20\", and I'll log it.\n\n"
				+ "🔒 Privacy: I keep only your expenses and an encrypted copy of this chat's id. "
				+ "An AI service reads your messages with personal details (phone, account, card numbers) hidden. "
				+ "Voice notes are turned into text by a speech service and I don't keep the recording. "
				+ "Receipt photos go to Google's AI as they are, and on its free plan Google may use them to improve "
				+ "its products, so cover anything private; I don't keep them. "
				+ "Send \"delete my data\" anytime to erase everything. By continuing you agree to this.\n"
				+ "Details: " + website.replaceAll("/+$", "") + "/privacy";
	}

	static final String HELP = """
			Type or say what you spent, or send a photo of a bill or payment:
			• spent 250 on lunch
			• auto 80, tea 20
			• kal 500 ka petrol upi
			Tap the buttons under an entry to fix or undo it.
			Ask: "how much on food this month?", "biggest expenses last week"
			Budgets: "food budget 5000", "monthly budget 20000", "budget"
			Friends: "lunch 1200 split with Rahul and Priya", "Rahul paid auto 80 for me", "paid Rahul 300", \
			"who owes me?"
			Commands: "login" opens your dashboard, "summary" shows your last 7 days, "undo" removes your last entry, \
			"delete my data" erases everything.""";

	static final String ALREADY_ON_WEBSITE = "🔑 You're already logged in here. To open the website on another device, send \"login\" to the bot on Telegram.";

	static final String TOO_MANY_CODES = "You've asked for several codes already. Please try again in 15 minutes.";

	static String loginCode(String code, long minutes, String dashboardUrl) {
		return "🔑 Your login code: " + code + "\n"
				+ "Enter it at " + dashboardUrl + "/login. It works once, for " + minutes + " minutes.\n"
				+ "Don't share it: anyone with this code can see your expenses.";
	}

	static final String NOTHING_THIS_WEEK = "📊 No expenses in the last 7 days, so there's nothing to sum up yet.";

	static final String WEEKLY_ON = "📊 Done. You'll get a summary every Monday morning.";

	static final String WEEKLY_OFF =
			"📊 Done. No more weekly summaries. Send \"weekly on\" to get them again, or \"summary\" anytime.";

	static final String HOW_TO_CORRECT =
			"To fix an entry, tap ✏️ Amount or ✏️ Category on it. Already saved? Tap ↩️ Undo and send it again.";

	static String dailyAllowanceUsed(int perDay) {
		return "🌙 That's " + perDay + " messages today, which is the most I can read for one person on my free AI plan. "
				+ "Nothing was saved. Please send it again tomorrow. Buttons and \"/undo\" still work.";
	}

	static final String NOT_UNDERSTOOD =
			"I didn't catch an expense there. Try something like \"spent 250 on lunch\". Send \"help\" for more.";

	static final String FROM_PHOTO = "🧾 From your photo:\n";

	static final String FROM_UNCLEAR_PHOTO = "🧾 That photo is hard to read, so please check this:\n";

	static final String PHOTO_WITHOUT_TOTAL =
			"🧾 I can see a bill but not the total. Please send a clearer photo, or type it, like \"lunch 250\".";

	static final String PHOTO_NOT_READ =
			"🧾 I couldn't find a bill or payment in that photo. Try a clear, straight photo of the whole bill, or type it.";

	static final String PHOTO_MONEY_RECEIVED =
			"💰 That looks like money you received, so I didn't log it. I only track what you spend.";

	static final String PHOTO_PAYMENT_FAILED = "That payment doesn't look completed, so I didn't log it.";

	static final String PHOTO_SEVERAL_PAYMENTS =
			"That's a list of payments. Please send one bill or payment per photo.";

	static final String VOICE_TOO_LONG =
			"🎤 That voice note is too long. Please keep it under " + SpeechToText.MAX_SECONDS + " seconds.";

	static final String VOICE_NOT_HEARD =
			"🎤 I couldn't make out any words. Please try again closer to the mic, or type it.";

	/** Shown above the answer to a voice note, so the user can see if something was misheard. */
	static String heard(String text) {
		return "🎤 “" + (text.length() <= 300 ? text : text.substring(0, 300) + "…") + "”\n";
	}

	static final String SEND_AMOUNT = "✏️ Send the right amount, like 250.";

	/** Replaces the old question once the amount is corrected; the new question follows below. */
	static String amountChanged(BigDecimal from, BigDecimal to, String currency, String merchant) {
		return "✏️ " + label(merchant) + ": " + money(from, currency) + " → " + money(to, currency);
	}

	static final String NOTHING_TO_UNDO = "There's nothing to undo yet.";

	static final String CONFIRM_DELETE = "⚠️ This erases all your expenses and settings for good. Are you sure?";

	static final String DELETED = "🗑️ Done. Everything is erased. Send a message anytime to start fresh.";

	static final String KEPT = "👍 Nothing was deleted.";

	static String noAmount(String merchant) {
		String what = merchant == null ? "that" : "\"" + merchant + "\"";
		return "I couldn't find an amount for " + what + ". Send it again with the amount, like \"lunch 250\".";
	}

	static String saved(BigDecimal amount, String currency, String merchant, String category, LocalDate date,
			PaymentMode mode, LocalDate today) {
		return "✅ Saved " + line(amount, currency, merchant, category, date, mode, today);
	}

	static String confirm(BigDecimal amount, String currency, String merchant, String category, LocalDate date,
			PaymentMode mode, LocalDate today) {
		return "Save " + line(amount, currency, merchant, category, date, mode, today) + "?";
	}

	static String removed(BigDecimal amount, String currency, String merchant) {
		return "↩️ Removed " + money(amount, currency) + " · " + label(merchant);
	}

	static String line(BigDecimal amount, String currency, String merchant, String category, LocalDate date,
			PaymentMode mode, LocalDate today) {
		StringBuilder line = new StringBuilder(money(amount, currency)).append(" · ").append(label(merchant));
		if (category != null) {
			line.append(" · ").append(category);
		}
		if (mode != null && mode != PaymentMode.OTHER) {
			line.append(" · ").append(mode.name());
		}
		if (date != null && !date.equals(today)) {
			line.append(" · ").append(date.equals(today.minusDays(1)) ? "yesterday" : DAY.format(date));
		}
		return line.toString();
	}

	static String money(BigDecimal amount, String currency) {
		return Money.format(amount, currency);
	}

	static String label(String merchant) {
		if (merchant == null || merchant.isBlank()) {
			return "Expense";
		}
		return Character.toUpperCase(merchant.charAt(0)) + merchant.substring(1);
	}
}
