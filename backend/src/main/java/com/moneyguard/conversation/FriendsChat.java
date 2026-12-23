package com.moneyguard.conversation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.moneyguard.agents.CategorizerAgent;
import com.moneyguard.agents.SplitAgent;
import com.moneyguard.agents.SplitAgent.Balances;
import com.moneyguard.agents.SplitAgent.Bill;
import com.moneyguard.agents.SplitAgent.Request;
import com.moneyguard.agents.SplitAgent.Settle;
import com.moneyguard.agents.SplitAgent.Unclear;
import com.moneyguard.budgets.BudgetService;
import com.moneyguard.common.Money;
import com.moneyguard.friends.Friend;
import com.moneyguard.friends.FriendLedger;
import com.moneyguard.friends.SplitMath;
import com.moneyguard.messaging.MessageHandler.Context;
import com.moneyguard.messaging.ReplyButton;
import com.moneyguard.transactions.ExpenseService;
import com.moneyguard.transactions.ExpenseView;
import com.moneyguard.users.User;

/**
 * Money shared with friends, in the chat: split bills, a friend paying for the user, paying back,
 * and "who owes me?". Only the user's own share becomes an expense, so totals and budgets show what
 * they really spent; what friends owe is kept apart in the {@link FriendLedger}.
 */
@Component
class FriendsChat {

	/** One answer: text and buttons. */
	record Answer(String text, List<List<ReplyButton>> buttons) {

		static Answer of(String text) {
			return new Answer(text, List.of());
		}
	}

	static final String HOW_TO = """
			🤝 To share costs with friends, send for example:
			• lunch 1200 split with Rahul, Priya and Sam
			• Rahul paid auto 80 for me
			• dinner 900, my part 200, Rahul 700
			• paid Rahul 300 · Priya gave me 200 · settled with Sam
			• who owes me?""";

	/** After an unsure answer: the message is kept for {@link SplitFollowUp#TTL}, so a short reply is enough. */
	static final String FOLLOW_UP = "Reply with what's missing, like \"I paid\" or \"Rahul paid\", or send it all again.";

	static final String ASK_MINE = "m";
	static final String ASK_SHARED = "s";
	static final String ASK_THEY_PAID = "f";
	static final String ASK_PAID_BACK = "b";
	static final String ASK_FOR_THEM = "o";

	private static final Pattern HAS_DIGIT = Pattern.compile("\\d");

	/**
	 * Words that say how a bill was shared. Without them ("coffee with Kevin 120") the message only
	 * says who was there, so the bot asks instead of guessing an equal split.
	 */
	private static final Pattern SAYS_HOW = Pattern.compile("(?iu).*(\\b(split|share|shared|sharing|ways|each|half|"
			+ "owes?|owed|baant\\p{L}*|aadha|for (me|us|him|her|them|everyone|all|both)|mere liye|hamare liye)\\b"
			+ "|\\bmy (part|share)\\b|\\p{L}'s\\b).*", Pattern.DOTALL);

	static final String NO_FRIENDS = "🤝 Nobody owes anything yet. Try \"lunch 1200 split with Rahul and Priya\".";

	private final SplitAgent agent;
	private final FriendLedger ledger;
	private final ExpenseService expenses;
	private final CategorizerAgent categorizer;
	private final BudgetService budgets;
	private final SplitFollowUp followUps;

	FriendsChat(SplitAgent agent, FriendLedger ledger, ExpenseService expenses, CategorizerAgent categorizer,
			BudgetService budgets, SplitFollowUp followUps) {
		this.followUps = followUps;
		this.agent = agent;
		this.ledger = ledger;
		this.expenses = expenses;
		this.categorizer = categorizer;
		this.budgets = budgets;
	}

	/** Empty when the message turned out not to be about friends ("lunch with Rahul 300" is just lunch). */
	Optional<Answer> reply(Context context, User user, String text) {
		ZoneId zone = ConversationService.zoneOf(user);
		LocalDate today = LocalDate.now(zone);
		UUID userId = user.getId();
		Request request = agent.read(userId, context.messageId(), text, zone);
		// "I paid" after an unsure answer: read it together with the message it answers.
		Optional<Kept> earlier = takeKept(userId);
		String read = text;
		if (earlier.isPresent() && (unsure(request) || request instanceof Unclear)) {
			read = earlier.get().text() + "\n" + text;
			request = agent.read(userId, context.messageId(), read, zone);
		}
		if (unsure(request)) {
			keep(userId, read, null);
		}
		if (request instanceof Unclear u && (u.notAboutFriends() || read.equals(text))) {
			// A friend is named, but the model can't say how they were part of it: ask, don't guess.
			if (HAS_DIGIT.matcher(read).find()) {
				return Optional.of(askHow(userId, read, null));
			}
			if (u.notAboutFriends()) {
				return Optional.empty();
			}
		}
		if (read.equals(text) && request instanceof Bill b && b.paidBy() == null && !SAYS_HOW.matcher(text).matches()) {
			// "coffee with Kevin 120": the user paid, but nothing says it was shared.
			String who = b.friends().isEmpty() ? null
					: names(b.friends().stream().map(SplitMath.Part::friend).toList());
			return Optional.of(askHow(userId, read, who));
		}
		return Optional.of(answer(context, user, request, today));
	}

	/**
	 * The user's tap on {@link #askHow}: the kept message is read again with their answer, so the
	 * model only has to find the amounts. Empty when the question has expired. "Just mine" is not
	 * handled here: it is an ordinary expense.
	 */
	Optional<Answer> answerHow(Context context, User user, Kept kept, String choice) {
		ZoneId zone = ConversationService.zoneOf(user);
		SplitAgent.Answered how = switch (choice) {
			case ASK_SHARED -> SplitAgent.Answered.SHARED;
			case ASK_FOR_THEM -> SplitAgent.Answered.FOR_THEM;
			case ASK_THEY_PAID -> SplitAgent.Answered.THEY_PAID;
			case ASK_PAID_BACK -> SplitAgent.Answered.PAID_BACK;
			default -> null;
		};
		if (how == null) {
			return Optional.empty();
		}
		List<String> named = namedFriends(user.getId(), kept.text());
		if (named.isEmpty() && kept.person() != null) {
			// Someone new, as the expense reader found them ("mom", "Ankit and Raj").
			named = java.util.Arrays.stream(kept.person().split("\\s*(,|\\band\\b|&)\\s*"))
				.filter(n -> !n.isBlank())
				.map(n -> Character.toUpperCase(n.charAt(0)) + n.substring(1))
				.toList();
		}
		Request request = agent.read(user.getId(), context.messageId(), kept.text(), zone, how, named);
		if (request instanceof Unclear) {
			keep(user.getId(), kept.text(), kept.person());
			return Optional.of(Answer.of("🤔 I still couldn't read it. Nothing is saved.\n" + FOLLOW_UP));
		}
		if (unsure(request)) {
			keep(user.getId(), kept.text(), kept.person());
		}
		return Optional.of(answer(context, user, request, LocalDate.now(zone)));
	}

	/** A message waiting for the user's answer, and who it mentions when the friends list can't tell. */
	record Kept(String text, String person) {
	}

	/** Between the person and the text; a control character nobody types. */
	private static final char SEPARATOR = '\u001F';

	private void keep(UUID userId, String text, String person) {
		followUps.remember(userId, person == null ? text : person + SEPARATOR + text);
	}

	/** The kept message, for a tap on {@link #askHow} or a short reply; it is then forgotten. */
	Optional<Kept> takeKept(UUID userId) {
		return followUps.take(userId).map(stored -> {
			int at = stored.indexOf(SEPARATOR);
			return at < 0 ? new Kept(stored, null) : new Kept(stored.substring(at + 1), stored.substring(0, at));
		});
	}

	/** What the button the user tapped said, to leave in place of the question. */
	static String chosen(String choice) {
		return switch (choice) {
			case ASK_MINE -> "👤 Just mine";
			case ASK_SHARED -> "🤝 I paid, we shared";
			case ASK_THEY_PAID -> "🙋 They paid for me";
			case ASK_PAID_BACK -> "💸 I paid them back";
			case ASK_FOR_THEM -> "🎁 I paid for them";
			default -> "";
		};
	}

	private Answer answer(Context context, User user, Request request, LocalDate today) {
		return switch (request) {
			case Bill bill -> bill(context, user, bill, today);
			case Settle settle -> settle(user, settle);
			case Balances b -> Answer.of(balances(user.getId(), b.friend()));
			case Unclear u -> Answer.of(HOW_TO + "\n\nOr just reply with what's missing.");
		};
	}

	/**
	 * "How was Kevin part of this?" with one button per way. The message is kept for the tap.
	 *
	 * @param person who the message mentions, when it is not a friend in the list yet ("mom"), or null
	 */
	Answer askHow(UUID userId, String text, String person) {
		keep(userId, text, person);
		Optional<String> who = Optional.ofNullable(person).map(p -> Character.toUpperCase(p.charAt(0)) + p.substring(1))
			.or(() -> namedFriend(userId, text));
		String name = who.orElse("your friend");
		String button = ButtonIds.FRIEND_QUESTION + ":";
		String verb = name.contains(" and ") ? " were " : " was ";
		return new Answer("🤔 How" + verb + name + " part of this? Nothing is saved yet.", List.of(
				List.of(new ReplyButton(button + ASK_MINE, "👤 Just mine"),
						new ReplyButton(button + ASK_SHARED, "🤝 I paid, we shared")),
				List.of(new ReplyButton(button + ASK_FOR_THEM, "🎁 I paid for " + who.orElse("them")),
						new ReplyButton(button + ASK_THEY_PAID, "🙋 " + who.orElse("They") + " paid for me")),
				List.of(new ReplyButton(button + ASK_PAID_BACK, "💸 I paid " + who.orElse("them") + " back"))));
	}

	/** The first friend in the list whose first name the message uses as a word. */
	private Optional<String> namedFriend(UUID userId, String text) {
		return namedFriends(userId, text).stream().findFirst();
	}

	/** Friends in the list whose first name the message uses as a word. */
	private List<String> namedFriends(UUID userId, String text) {
		String lower = text.toLowerCase(java.util.Locale.ROOT);
		return names(userId).stream()
			.filter(n -> Pattern.compile("(?<![\\p{L}])" + Pattern.quote(n.split(" ")[0].toLowerCase(java.util.Locale.ROOT))
					+ "(?![\\p{L}])").matcher(lower).find())
			.toList();
	}

	/** Whether a message about friends is waiting for the rest of it. */
	boolean waiting(UUID userId) {
		return followUps.waiting(userId);
	}

	/** Worth asking again about: the reading is doubtful or its parts don't add up. */
	private static boolean unsure(Request request) {
		return switch (request) {
			case Unclear u -> !u.notAboutFriends();
			case Bill b -> b.confidence() < ConversationService.CONFIDENT || !addsUp(b);
			case Settle s -> s.confidence() < ConversationService.CONFIDENT;
			case Balances b -> false;
		};
	}

	private static boolean addsUp(Bill b) {
		try {
			SplitMath.divide(b.total(), b.meIncluded(), b.myPart(), b.friends(), b.headcount());
			return true;
		}
		catch (SplitMath.DoesNotAddUp e) {
			return false;
		}
	}

	/** The user's friends' names, so the router can spot them. */
	List<String> names(UUID userId) {
		return ledger.balances(userId).stream().map(FriendLedger.Balance::name).toList();
	}

	private Answer bill(Context context, User user, Bill bill, LocalDate today) {
		if (bill.confidence() < ConversationService.CONFIDENT) {
			return Answer.of("🤔 I'm not sure I got who paid and who shared. Nothing is saved.\n" + FOLLOW_UP);
		}
		SplitMath.Shares shares;
		try {
			shares = SplitMath.divide(bill.total(), bill.meIncluded(), bill.myPart(), bill.friends(),
					bill.headcount());
		}
		catch (SplitMath.DoesNotAddUp e) {
			return Answer.of("🤔 " + e.getMessage() + " Nothing is saved.\n" + FOLLOW_UP);
		}

		UUID userId = user.getId();
		List<String> newFriends = new ArrayList<>();
		Map<Friend, BigDecimal> owed = new LinkedHashMap<>();
		Friend payer = null;
		if (bill.paidBy() == null) {
			shares.friends().forEach((name, part) -> owed.merge(friend(userId, name, newFriends), part, BigDecimal::add));
		}
		else {
			payer = friend(userId, bill.paidBy(), newFriends);
			owed.put(payer, shares.mine().negate());
		}

		String what = bill.merchant() == null ? "Shared bill" : Replies.label(bill.merchant());
		ExpenseView saved = null;
		if (shares.mine().signum() > 0) {
			var category = categorizer.categorize(userId, context.messageId(), bill.merchant(), bill.categoryHint());
			String note = payer != null ? "Paid by " + payer.getName()
					: "Split " + Money.format(bill.total(), Money.RUPEES) + " with " + names(shares.friends().keySet());
			saved = expenses.record(userId, new ExpenseService.NewExpense(shares.mine(), Money.RUPEES,
					bill.merchant(), bill.date(), payer == null ? bill.paymentMode() : null, bill.confidence()),
					category.category(), context.messageId(), note);
		}
		UUID group = ledger.recordBill(userId, owed, saved == null ? null : saved.id(), what, bill.date());

		StringBuilder text = new StringBuilder();
		if (saved != null) {
			text.append("✅ Saved ").append(payer == null && !owed.isEmpty() ? "your share " : "")
				.append(Replies.line(saved.amount(), saved.currency(), saved.merchant(), saved.category(), saved.date(),
						saved.paymentMode(), today));
			if (payer != null) {
				text.append(", paid by ").append(payer.getName());
			}
			text.append('\n');
		}
		text.append("🤝 ");
		if (payer != null) {
			text.append("You owe ").append(payer.getName()).append(' ').append(rupees(shares.mine())).append('.');
		}
		else if (shares.friends().isEmpty()) {
			text.append("You paid ").append(rupees(bill.total())).append('.');
		}
		else {
			text.append(saved == null ? "" : "You paid " + rupees(bill.total()) + ". ").append(whoOwes(shares.friends()));
			if (saved == null) {
				text.append(" for ").append(what).append(". Not counted as your spending.");
			}
			else {
				text.append('.');
			}
		}
		for (Map.Entry<Friend, BigDecimal> e : owed.entrySet()) {
			BigDecimal all = ledger.balance(userId, e.getKey());
			if (all.compareTo(e.getValue()) != 0) {
				text.append("\nIn all: ").append(owes(e.getKey().getName(), all)).append('.');
			}
		}
		if (shares.unnamed() > 0) {
			text.append("\nThe other ").append(shares.unnamed() == 1 ? "person isn't" : shares.unnamed() + " aren't")
				.append(" tracked. Name them next time to keep count.");
		}
		if (!newFriends.isEmpty()) {
			text.append("\n🆕 New: ").append(names(newFriends)).append(". If that's a typo, tap Undo.");
		}
		if (saved != null) {
			text.append(budgets.warnings(userId, saved, today));
			return new Answer(text.toString(), ConversationService.savedButtons(saved.id()));
		}
		return new Answer(text.toString(), undoButton(group));
	}

	private Answer settle(User user, Settle settle) {
		UUID userId = user.getId();
		Optional<Friend> found = ledger.find(userId, settle.friend());
		if (found.isEmpty()) {
			return Answer.of("🤝 You and " + settle.friend() + " have nothing to settle yet.");
		}
		Friend friend = found.get();
		BigDecimal before = ledger.balance(userId, friend);
		BigDecimal amount = settle.amount();
		boolean byMe = settle.byMe();
		if (amount == null) {
			if (before.signum() == 0) {
				return Answer.of("🤝 You and " + friend.getName() + " are already even.");
			}
			amount = before.abs(); // "settled with Sam": whoever owed paid it all
			byMe = before.signum() < 0;
		}
		else if (settle.confidence() < ConversationService.CONFIDENT) {
			return Answer.of("🤔 I'm not sure who paid whom. Nothing is saved.\n" + FOLLOW_UP);
		}
		UUID group = ledger.settle(userId, friend, amount, byMe, settle.date());
		BigDecimal after = ledger.balance(userId, friend);
		String paid = byMe ? "You paid " + friend.getName() + " " + rupees(amount)
				: friend.getName() + " paid you " + rupees(amount);
		return new Answer("🤝 Noted: " + paid + ". " + capitalize(owes(friend.getName(), after)) + ".",
				undoButton(group));
	}

	private String balances(UUID userId, String name) {
		if (name != null) {
			return ledger.find(userId, name)
				.map(f -> "🤝 " + capitalize(owes(f.getName(), ledger.balance(userId, f))) + ".")
				.orElse("🤝 I don't know " + name + " yet. Nothing is owed.");
		}
		List<FriendLedger.Balance> open = ledger.balances(userId).stream().filter(b -> !b.even()).toList();
		if (open.isEmpty()) {
			return ledger.balances(userId).isEmpty() ? NO_FRIENDS : "🤝 You and your friends are all even.";
		}
		StringBuilder text = new StringBuilder("🤝 Friends:");
		BigDecimal net = BigDecimal.ZERO;
		for (FriendLedger.Balance b : open) {
			text.append("\n• ").append(capitalize(owes(b.name(), b.amount())));
			net = net.add(b.amount());
		}
		if (open.size() > 1) {
			text.append("\nAltogether ").append(net.signum() >= 0 ? "you are owed " + rupees(net)
					: "you owe " + rupees(net.negate())).append('.');
		}
		return text.toString();
	}

	private Friend friend(UUID userId, String name, List<String> newFriends) {
		FriendLedger.Found found = ledger.friend(userId, name);
		if (found.isNew()) {
			newFriends.add(found.friend().getName());
		}
		return found.friend();
	}

	static List<List<ReplyButton>> undoButton(UUID group) {
		return List.of(List.of(new ReplyButton(ButtonIds.of(ButtonIds.UNDO, ButtonIds.friendGroup(group)), "↩️ Undo")));
	}

	/** "Rahul, Priya and Sam owe you ₹300 each" or one clause per friend. */
	private static String whoOwes(Map<String, BigDecimal> parts) {
		if (parts.isEmpty()) {
			return "";
		}
		if (parts.values().stream().distinct().count() == 1) {
			BigDecimal each = parts.values().iterator().next();
			return parts.size() == 1 ? parts.keySet().iterator().next() + " owes you " + rupees(each)
					: names(parts.keySet()) + " owe you " + rupees(each) + " each";
		}
		List<String> clauses = parts.entrySet().stream().map(e -> e.getKey() + " owes you " + rupees(e.getValue()))
			.toList();
		return names(clauses);
	}

	/** "Rahul owes you ₹80", "you owe Rahul ₹80" or "you and Rahul are even". */
	static String owes(String name, BigDecimal balance) {
		return switch (balance.signum()) {
			case 1 -> name + " owes you " + rupees(balance);
			case -1 -> "you owe " + name + " " + rupees(balance.negate());
			default -> "you and " + name + " are even";
		};
	}

	static String names(java.util.Collection<String> names) {
		List<String> list = List.copyOf(names);
		if (list.size() <= 1) {
			return String.join("", list);
		}
		return String.join(", ", list.subList(0, list.size() - 1)) + " and " + list.getLast();
	}

	private static String rupees(BigDecimal amount) {
		return Money.format(amount, Money.RUPEES);
	}

	private static String capitalize(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}
}
