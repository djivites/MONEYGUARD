package com.moneyguard.conversation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.conversation.PendingExpenseStore.AwaitedAmount;
import com.moneyguard.messaging.MessagingChannel;
import com.moneyguard.users.User;

/**
 * The "✏️ Amount" button on an unsaved expense: the user taps it, sends just the right amount, and
 * is asked to confirm again (FR-6). Any other message in between is handled as usual.
 */
@Component
class AmountCorrection {

	private static final String CURRENCY = "(?:₹|rs\\.?|inr|rupees?|rupaye|rupaiya|रुपये|रुपए|रुपया|/-)";
	private static final String NUMBER = "(\\d[\\d,]{0,12}(?:\\.\\d{1,2})?)";

	/**
	 * A message that is only an amount: "50", "₹1,250", "no, it was 50 rupees", "50 not 15".
	 * Hindi "15 nahi 50" is left out on purpose: there the right amount comes last.
	 */
	private static final Pattern ONLY_AMOUNT = Pattern.compile(
			"^(?:(?:no|nope|nahi|नहीं|actually|sorry|it'?s|it|is|was|make|only|just)\\b?[\\s,]+)*"
					+ CURRENCY + "?\\s*" + NUMBER + "\\s*" + CURRENCY + "?"
					+ "(?:\\s*,?\\s*not\\s+" + CURRENCY + "?\\s*[\\d,.]+\\s*" + CURRENCY + "?)?[\\s.!।]*$",
			Pattern.CASE_INSENSITIVE);

	private static final BigDecimal MAX = new BigDecimal("10000000");

	private final PendingExpenseStore drafts;
	private final MessagingChannel channel;
	private final CategoryRepository categories;

	AmountCorrection(PendingExpenseStore drafts, MessagingChannel channel, CategoryRepository categories) {
		this.drafts = drafts;
		this.channel = channel;
		this.categories = categories;
	}

	/** Asks for the amount. The buttons stay, so the user can still save or cancel instead. */
	void ask(String chat, String messageRef, PendingExpense draft, LocalDate today) {
		drafts.awaitAmount(draft.userId(), new AwaitedAmount(draft.token(), messageRef));
		channel.edit(chat, messageRef, question(draft, today) + "\n" + Replies.SEND_AMOUNT,
				ConversationService.draftButtons(draft.token()));
	}

	/** Uses the message as the awaited amount; false if none is awaited or it is not just an amount. */
	boolean answer(String chat, User user, String text, String heard) {
		return parse(text).map(amount -> apply(chat, user, amount, heard)).orElse(false);
	}

	/** Changes the waiting expense to this amount and asks again; false if none is waiting. */
	boolean apply(String chat, User user, BigDecimal amount, String heard) {
		AwaitedAmount awaited = drafts.awaitedAmount(user.getId()).orElse(null);
		if (awaited == null) {
			return false;
		}
		PendingExpense draft = drafts.find(awaited.token()).filter(d -> d.userId().equals(user.getId())).orElse(null);
		if (draft == null) {
			return false; // saved, cancelled or expired meanwhile
		}
		PendingExpense updated = draft.withAmount(amount);
		drafts.save(updated);
		LocalDate today = LocalDate.now(ConversationService.zoneOf(user));
		channel.edit(chat, awaited.messageRef(),
				Replies.amountChanged(draft.amount(), amount, draft.currency(), draft.merchant()), List.of());
		channel.send(chat, heard + question(updated, today), ConversationService.draftButtons(updated.token()));
		drafts.stopAwaitingAmount(user.getId());
		return true;
	}

	static Optional<BigDecimal> parse(String text) {
		Matcher m = ONLY_AMOUNT.matcher(text == null ? "" : text.trim());
		if (!m.matches()) {
			return Optional.empty();
		}
		BigDecimal amount = new BigDecimal(m.group(1).replace(",", "")).setScale(2);
		return amount.signum() > 0 && amount.compareTo(MAX) <= 0 ? Optional.of(amount) : Optional.empty();
	}

	private String question(PendingExpense d, LocalDate today) {
		String category = categories.findById(d.categoryId()).map(Category::getName).orElse(null);
		return Replies.confirm(d.amount(), d.currency(), d.merchant(), category, d.date(), d.paymentMode(), today);
	}
}
