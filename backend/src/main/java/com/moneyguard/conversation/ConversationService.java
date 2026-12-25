package com.moneyguard.conversation;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.moneyguard.agents.CategorizerAgent;
import com.moneyguard.agents.ExtractedExpense;
import com.moneyguard.agents.ExtractionAgent;
import com.moneyguard.agents.Intent;
import com.moneyguard.agents.ReceiptAgent;
import com.moneyguard.agents.ReceiptAgent.Reading;
import com.moneyguard.agents.Route;
import com.moneyguard.agents.RouterAgent;
import com.moneyguard.auth.AuthProperties;
import com.moneyguard.auth.LoginCodeService;
import com.moneyguard.budgets.BudgetChat;
import com.moneyguard.budgets.BudgetService;
import com.moneyguard.insights.SpendingChat;
import com.moneyguard.insights.WeeklySummary;
import com.moneyguard.messaging.IncomingMessage;
import com.moneyguard.messaging.MessageHandler;
import com.moneyguard.messaging.MessageType;
import com.moneyguard.messaging.MessagingChannel;
import com.moneyguard.messaging.ReplyButton;
import com.moneyguard.speech.SpeechToText;
import com.moneyguard.transactions.ExpenseService;
import com.moneyguard.transactions.ExpenseView;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;
import com.moneyguard.webchat.WebChat;

/**
 * Talks to the user. A text message goes router → extraction → categorizer; a confident result
 * is saved at once with Undo/Category buttons, a doubtful one is held as a draft and the user is
 * asked once with buttons (FR-5, FR-6). No database transaction is held open across AI calls.
 */
@Service
public class ConversationService implements MessageHandler {

	/** Extraction confidence at or above which an expense is saved without asking. */
	static final double CONFIDENT = 0.8;

	static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Kolkata");

	private static final Pattern HAS_DIGIT = Pattern.compile("\\d");

	private final UserRepository users;
	private final MessagingChannel channel;
	private final RouterAgent router;
	private final ExtractionAgent extraction;
	private final CategorizerAgent categorizer;
	private final ExpenseService expenses;
	private final PendingExpenseStore drafts;
	private final ButtonActions buttons;
	private final LoginCodeService loginCodes;
	private final AuthProperties auth;
	private final VoiceNotes voice;
	private final AmountCorrection amounts;
	private final ReceiptAgent receipts;
	private final SpendingChat questions;
	private final BudgetChat budgetChat;
	private final BudgetService budgets;
	private final WeeklySummary weekly;
	private final FriendsChat friends;
	private final DailyAllowance allowance;

	ConversationService(UserRepository users, MessagingChannel channel, RouterAgent router,
			ExtractionAgent extraction, CategorizerAgent categorizer, ExpenseService expenses,
			PendingExpenseStore drafts, ButtonActions buttons,
			LoginCodeService loginCodes, AuthProperties auth, VoiceNotes voice,
			AmountCorrection amounts, ReceiptAgent receipts, SpendingChat questions, BudgetChat budgetChat,
			BudgetService budgets, WeeklySummary weekly, FriendsChat friends, DailyAllowance allowance) {
		this.users = users;
		this.channel = channel;
		this.router = router;
		this.extraction = extraction;
		this.categorizer = categorizer;
		this.expenses = expenses;
		this.drafts = drafts;
		this.buttons = buttons;
		this.loginCodes = loginCodes;
		this.auth = auth;
		this.voice = voice;
		this.amounts = amounts;
		this.receipts = receipts;
		this.questions = questions;
		this.budgetChat = budgetChat;
		this.budgets = budgets;
		this.weekly = weekly;
		this.friends = friends;
		this.allowance = allowance;
	}

	@Override
	public void handle(Context context) {
		IncomingMessage message = context.message();
		User user = users.findById(context.userId()).orElseThrow();
		String chat = message.senderId();

		if (user.getConsentAt() == null) {
			channel.send(chat, Replies.welcome(user.getName(), auth.dashboardUrl()));
			user.setConsentAt(Instant.now());
			users.save(user);
		}

		if (needsAi(message) && !allowance.tryUse(user.getId(), today(user))) {
			channel.send(chat, Replies.dailyAllowanceUsed(allowance.perDay()));
			return;
		}

		switch (message.type()) {
			case TEXT -> handleText(context, user);
			case BUTTON_REPLY -> {
				String data = message.button().data();
				if (data != null && data.startsWith(ButtonIds.FRIEND_QUESTION + ":")) {
					answerFriendQuestion(context, user, data.substring(2));
				}
				else {
					buttons.handle(context, user);
				}
			}
			case VOICE -> handleVoice(context, user);
			case IMAGE -> handlePhoto(context, user);
			case UNSUPPORTED -> channel.send(chat, Replies.HELP);
		}
	}

	/** Text, voice notes and photos are read by an AI; button taps and "/" commands are not counted. */
	private static boolean needsAi(IncomingMessage message) {
		return switch (message.type()) {
			case VOICE, IMAGE -> true;
			case TEXT -> message.text() == null || !message.text().strip().startsWith("/");
			default -> false;
		};
	}

	private void handleVoice(Context context, User user) {
		IncomingMessage message = context.message();
		if (message.mediaSeconds() != null && message.mediaSeconds() > SpeechToText.MAX_SECONDS) {
			channel.send(message.senderId(), Replies.VOICE_TOO_LONG);
			return;
		}
		voice.listen(user.getId(), context.messageId(), message.mediaId()).ifPresentOrElse(
				said -> handleText(new Context(context.messageId(), context.userId(), message.withText(said)), user),
				() -> channel.send(message.senderId(), Replies.VOICE_NOT_HEARD));
	}

	private void handlePhoto(Context context, User user) {
		IncomingMessage message = context.message();
		String chat = message.senderId();
		Reading reading = receipts.read(user.getId(), context.messageId(), channel.downloadMedia(message.mediaId()),
				message.text(), LocalDate.now(zoneOf(user)));
		switch (reading.kind()) {
			case EXPENSE -> {
				ExtractedExpense e = reading.expense();
				if (e.amount() == null) {
					channel.send(chat, Replies.PHOTO_WITHOUT_TOTAL);
					return;
				}
				// A misread digit looks as sure as a right one, so photos always ask.
				askToSave(context, user, e, categorize(context, user, e),
						e.confidence() >= CONFIDENT ? Replies.FROM_PHOTO : Replies.FROM_UNCLEAR_PHOTO);
			}
			case MONEY_RECEIVED -> channel.send(chat, Replies.PHOTO_MONEY_RECEIVED);
			case FAILED_PAYMENT -> channel.send(chat, Replies.PHOTO_PAYMENT_FAILED);
			case SEVERAL_PAYMENTS -> channel.send(chat, Replies.PHOTO_SEVERAL_PAYMENTS);
			case OTHER -> {
				if (message.text() == null || message.text().isBlank()) {
					channel.send(chat, Replies.PHOTO_NOT_READ);
				}
				else {
					handleText(context, user); // a picture of the food with "lunch 250" under it
				}
			}
		}
	}

	/** Also answers voice notes, whose text is what was heard; every answer then starts by quoting it. */
	private void handleText(Context context, User user) {
		String chat = context.message().senderId();
		String heard = isVoice(context) ? Replies.heard(context.message().text()) : "";
		if (amounts.answer(chat, user, context.message().text(), heard)) {
			return;
		}
		Route route = router.route(user.getId(), context.messageId(), context.message().text(),
				friends.names(user.getId()));
		Intent intent = route.intent();
		if (friends.waiting(user.getId()) && (intent == Intent.OTHER || intent == Intent.CORRECTION)) {
			intent = Intent.SPLIT; // "I paid" answers "who paid?"; a new expense such as "coffee 50" stays one
		}
		switch (intent) {
			case EXPENSE -> logExpenses(context, user, heard);
			case QUESTION -> channel.send(chat, heard
					+ questions.answer(user.getId(), context.messageId(), context.message().text(), today(user)));
			case BUDGET -> channel.send(chat,
					heard + budgetChat.reply(user.getId(), context.message().text(), today(user)));
			case SPLIT -> {
				Optional<FriendsChat.Answer> answer = friends.reply(context, user, context.message().text());
				if (answer.isPresent()) {
					channel.send(chat, heard + answer.get().text(), answer.get().buttons());
				}
				else if (HAS_DIGIT.matcher(context.message().text()).find()) {
					logExpenses(context, user, heard); // a friend was named, but it's an ordinary expense
				}
				else {
					channel.send(chat, heard + Replies.NOT_UNDERSTOOD);
				}
			}
			case CORRECTION -> channel.send(chat, heard + Replies.HOW_TO_CORRECT);
			case COMMAND -> runCommand(chat, user, route.command());
			case GREETING -> channel.send(chat, heard + Replies.HELP);
			case OTHER -> channel.send(chat, heard + Replies.NOT_UNDERSTOOD);
		}
	}

	private void runCommand(String chat, User user, String command) {
		switch (command == null ? "help" : command) {
			case "undo" -> {
				channel.send(chat, expenses.undoLast(user.getId())
					.map(v -> Replies.removed(v.amount(), v.currency(), v.merchant()))
					.orElse(Replies.NOTHING_TO_UNDO));
			}
			case "login" -> channel.send(chat, WebChat.isWeb(chat) ? Replies.ALREADY_ON_WEBSITE
					: loginCodes.issue(user.getId())
						.map(code -> Replies.loginCode(code, LoginCodeService.VALID_FOR.toMinutes(), auth.dashboardUrl()))
						.orElse(Replies.TOO_MANY_CODES));
			case "summary" -> channel.send(chat, weekly.write(user.getId(), today(user).minusDays(6), today(user))
				.orElse(Replies.NOTHING_THIS_WEEK));
			case "weekly_on", "weekly_off" -> {
				boolean on = command.equals("weekly_on");
				user.setWeeklySummary(on);
				users.save(user);
				channel.send(chat, on ? Replies.WEEKLY_ON : Replies.WEEKLY_OFF);
			}
			case "delete_data" -> channel.send(chat, Replies.CONFIRM_DELETE,
					List.of(List.of(new ReplyButton(ButtonIds.DELETE_YES, "🗑️ Yes, erase everything"),
							new ReplyButton(ButtonIds.DELETE_NO, "Keep my data"))));
			default -> channel.send(chat, Replies.HELP);
		}
	}

	/** A tap on "How was Kevin part of this?": the waiting message, read again with the answer. */
	private void answerFriendQuestion(Context context, User user, String choice) {
		IncomingMessage.ButtonPress press = context.message().button();
		String chat = context.message().senderId();
		channel.acknowledge(press.interactionId(), null);
		Optional<FriendsChat.Kept> kept = friends.takeKept(user.getId());
		if (kept.isEmpty()) {
			channel.edit(chat, press.messageRef(), "⌛ That question has expired. Send the expense again.", List.of());
			return;
		}
		channel.edit(chat, press.messageRef(), FriendsChat.chosen(choice), List.of());
		Context asText = new Context(context.messageId(), context.userId(), context.message().withText(kept.get().text()));
		if (FriendsChat.ASK_MINE.equals(choice)) {
			logExpenses(asText, user, "", false);
			return;
		}
		friends.answerHow(asText, user, kept.get(), choice).ifPresentOrElse(
				a -> channel.send(chat, a.text(), a.buttons()), () -> channel.send(chat, Replies.NOT_UNDERSTOOD));
	}

	private void logExpenses(Context context, User user, String heard) {
		logExpenses(context, user, heard, true);
	}

	/**
	 * @param askAboutPeople when the message mentions someone else ("dinner with Ankit 300"), ask how
	 *                       they were part of it before saving; false once the user said "just mine"
	 */
	private void logExpenses(Context context, User user, String heard, boolean askAboutPeople) {
		String chat = context.message().senderId();
		ZoneId zone = zoneOf(user);
		LocalDate today = LocalDate.now(zone);

		ExtractionAgent.Reading reading = extraction.read(user.getId(), context.messageId(),
				context.message().text(), zone);
		List<ExtractedExpense> found = reading.expenses();
		if (askAboutPeople && reading.person() != null && found.size() == 1 && found.getFirst().amount() != null) {
			FriendsChat.Answer question = friends.askHow(user.getId(), context.message().text(), reading.person());
			channel.send(chat, heard + question.text(), question.buttons());
			return;
		}
		if (found.isEmpty()) {
			channel.send(chat, heard + Replies.NOT_UNDERSTOOD);
			return;
		}
		// "fifty rupees" as the answer to "✏️ Amount": the model read the words, but it names no shop.
		ExtractedExpense first = found.getFirst();
		if (found.size() == 1 && first.merchant() == null && first.amount() != null
				&& amounts.apply(chat, user, first.amount(), heard)) {
			return;
		}
		// A misheard amount ("fifteen" for "fifty") still reads like a sure one, so voice always asks.
		boolean maySaveAtOnce = !isVoice(context);
		for (ExtractedExpense e : found) {
			String quote = e == found.getFirst() ? heard : "";
			if (e.amount() == null) {
				channel.send(chat, quote + Replies.noAmount(e.merchant()));
				continue;
			}
			CategorizerAgent.Result category = categorize(context, user, e);
			if (maySaveAtOnce && e.confidence() >= CONFIDENT) {
				ExpenseView saved = expenses.record(user.getId(), new ExpenseService.NewExpense(e.amount(),
						e.currency(), e.merchant(), e.date(), e.paymentMode(), e.confidence()),
						category.category(), context.messageId());
				channel.send(chat, Replies.saved(saved.amount(), saved.currency(), saved.merchant(),
						saved.category(), saved.date(), saved.paymentMode(), today)
						+ budgets.warnings(user.getId(), saved, today), savedButtons(saved.id()));
			}
			else {
				askToSave(context, user, e, category, quote);
			}
		}
	}

	private CategorizerAgent.Result categorize(Context context, User user, ExtractedExpense e) {
		return categorizer.categorize(user.getId(), context.messageId(), e.merchant(), e.categoryHint());
	}

	/** Keeps the expense as a draft and asks the user to confirm it. */
	private void askToSave(Context context, User user, ExtractedExpense e, CategorizerAgent.Result category,
			String intro) {
		PendingExpense draft = new PendingExpense(PendingExpense.newToken(), user.getId(), context.messageId(),
				e.amount(), e.currency(), e.merchant(), e.date(), e.paymentMode(), category.category().getId(),
				e.confidence());
		drafts.save(draft);
		channel.send(context.message().senderId(), intro + Replies.confirm(e.amount(), e.currency(), e.merchant(),
				category.category().getName(), e.date(), e.paymentMode(), LocalDate.now(zoneOf(user))),
				draftButtons(draft.token()));
	}

	private static boolean isVoice(Context context) {
		return context.message().type() == MessageType.VOICE;
	}

	static List<List<ReplyButton>> savedButtons(UUID transactionId) {
		String target = ButtonIds.transaction(transactionId);
		return List.of(List.of(
				new ReplyButton(ButtonIds.of(ButtonIds.UNDO, target), "↩️ Undo"),
				new ReplyButton(ButtonIds.of(ButtonIds.CHOOSE_CATEGORY, target), "✏️ Category")));
	}

	static List<List<ReplyButton>> draftButtons(String token) {
		String target = ButtonIds.draft(token);
		return List.of(
				List.of(new ReplyButton(ButtonIds.of(ButtonIds.SAVE, target), "✅ Save"),
						new ReplyButton(ButtonIds.of(ButtonIds.CANCEL, target), "❌ Cancel")),
				List.of(new ReplyButton(ButtonIds.of(ButtonIds.CHANGE_AMOUNT, target), "✏️ Amount"),
						new ReplyButton(ButtonIds.of(ButtonIds.CHOOSE_CATEGORY, target), "✏️ Category")));
	}

	private static LocalDate today(User user) {
		return LocalDate.now(zoneOf(user));
	}

	static ZoneId zoneOf(User user) {
		try {
			return user.getTimezone() == null ? DEFAULT_ZONE : ZoneId.of(user.getTimezone());
		}
		catch (DateTimeException e) {
			return DEFAULT_ZONE;
		}
	}
}
