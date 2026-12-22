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
		Optional<String> earlier = followUps.take(userId);
		String read = text;
		if (earlier.isPresent() && (unsure(request) || request instanceof Unclear)) {
			read = earlier.get() + "\n" + text;
			request = agent.read(userId, context.messageId(), read, zone);
		}
		if (unsure(request)) {
			followUps.remember(userId, read);
		}
		return Optional.ofNullable(switch (request) {
			case Bill bill -> bill(context, user, bill, today);
			case Settle settle -> settle(user, settle);
			case Balances b -> Answer.of(balances(user.getId(), b.friend()));
			case Unclear u -> u.notAboutFriends() ? null : Answer.of(HOW_TO + "\n\nOr just reply with what's missing.");
		});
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
