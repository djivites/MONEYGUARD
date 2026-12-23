package com.moneyguard.agents;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.moneyguard.ai.LlmProvider;
import com.moneyguard.audit.AuditService;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.friends.SplitMath;
import com.moneyguard.transactions.PaymentMode;

/**
 * Reads a message about money shared with friends: a bill split, a friend paying for the user,
 * money paid back, or "who owes me?". The LLM only says who paid, how much and who shared; it
 * never divides anything. {@link SplitMath} does the sums, and every amount must be in the message.
 */
@Component
public class SplitAgent {

	static final String AGENT = "split";

	/** Not friends' names, whatever the model says. */
	private static final Set<String> NOT_NAMES = Set.of("me", "i", "myself", "self", "mine", "you", "us", "we",
			"everyone", "everybody", "all", "friends", "friend", "others", "them", "mujhe", "main", "mai", "hum",
			"sab", "sabhi", "mera", "meri", "mere");
	private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{M}][\\p{L}\\p{M} .'-]{0,39}");

	static final String SYSTEM_PROMPT = """
			You read one chat message sent to an expense tracker in India about money shared with
			friends. It may be English, Hindi or Hinglish. Today is %s (%s). "I", "me", "mujhe",
			"mere liye" mean the user. Never calculate or divide anything; copy amounts as written.
			A last line in brackets is the user's own answer to "how was your friend part of this?". It
			is always right: where it and the message disagree (who paid, or whether it was paying
			back), follow the brackets, and take only the amount and what it was for from the message.

			kind:
			- SHARED: a bill or purchase someone paid and others had a part of ("lunch 1200 split
			  with Rahul and Priya", "Rahul paid auto 80 for me", "I paid 500 for Sam's ticket").
			  The user is logging their own spending, so "<friend> paid X for <something>" without
			  saying for whom means the friend paid for the user: SHARED, paidBy the friend, people
			  empty ("Kevin paid 30 for cab", "Rahul ne 200 diye lunch ke").
			- SETTLE: money paid back to settle up, not a new purchase ("paid Rahul 300",
			  "Priya gave me back 200", "settled with Sam").
			- BALANCE: asks who owes whom ("who owes me?", "how much do I owe Rahul?").
			- OTHER: anything else, including the user's own spending with a friend along ("lunch
			  with Rahul 300", "I paid 250 for lunch").

			Fields:
			- amount: the whole bill (SHARED) or the money paid back (SETTLE), as a number in rupees;
			  "1.2k" = 1200. Null if none is said ("settled with Sam").
			- merchant: what the bill was for or the shop, short ("lunch", "auto", "Swiggy"), in English letters.
			- date: ISO yyyy-MM-dd; "kal" in the past = yesterday; today if not said; never in the future.
			- paymentMode: UPI, CASH, CARD, NETBANKING, WALLET, OTHER, or null.
			- category: the best fitting category name from this list, or null:
			%s
			- paidBy: "me" if the user paid, otherwise the friend's name exactly as written.
			- people: the names of every friend (not the user) who had a part of the bill, as a list of
			  names: ["Rahul", "Priya", "Sam"]. Include the friend who paid only if they also had a
			  part ("Rahul paid lunch for all of us" includes Rahul). Empty only when no friend shares.
			- parts: only the friends whose own part the message states, with that amount:
			  [{"name": "Rahul", "amount": 400}]. Usually empty.
			- meIncluded: false only when the user had no part ("I paid for Sam's ticket").
			- myPart: the user's own part when the message states it, else null.
			- headcount: the number of people sharing, the user included, when said as a number
			  ("split 4 ways", "for 3 of us"), else null.
			- friend: for SETTLE and BALANCE, the one friend named, else null. For SETTLE, paidBy
			  says who paid whom: "me" when the user paid the friend back.
			- confidence: 0 to 1, how sure you are of who paid, the amount and who shared.""";

	public record LlmSplit(String kind, Double amount, String merchant, String date, String paymentMode,
			String category, String paidBy, List<String> people, List<Part> parts, Boolean meIncluded, Double myPart, Integer headcount,
			String friend, Double confidence) {

		/** A friend's own part, when the message states it. */
		public record Part(String name, Double amount) {
		}
	}

	/** What the message asks for, after checking. */
	public sealed interface Request permits Bill, Settle, Balances, Unclear {
	}

	/**
	 * A shared bill. {@code paidBy} is null when the user paid.
	 *
	 * @param friends each friend with their stated part, or null for an equal part
	 */
	public record Bill(BigDecimal total, String merchant, LocalDate date, PaymentMode paymentMode, String categoryHint,
			String paidBy, boolean meIncluded, BigDecimal myPart, List<SplitMath.Part> friends, int headcount,
			double confidence, List<String> issues) implements Request {
	}

	/** Money paid back. {@code amount} is null for "settle everything"; {@code byMe} when the user paid. */
	public record Settle(String friend, BigDecimal amount, boolean byMe, LocalDate date, double confidence,
			List<String> issues) implements Request {
	}

	/** "Who owes me?", or about one friend when {@code friend} is set. */
	public record Balances(String friend) implements Request {
	}

	public record Unclear(List<String> issues) implements Request {

		/** The model said the message is not about friends at all. */
		public boolean notAboutFriends() {
			return issues.stream().anyMatch(i -> i.startsWith("kind "));
		}
	}

	private final LlmProvider llm;
	private final AuditService audit;
	private final CategoryRepository categories;

	public SplitAgent(LlmProvider llm, AuditService audit, CategoryRepository categories) {
		this.llm = llm;
		this.audit = audit;
		this.categories = categories;
	}

	public Request read(UUID userId, long messageId, String text, ZoneId zone) {
		LocalDate today = LocalDate.now(zone);
		List<Category> all = categories.findAllByOrderByIdAsc();
		String prompt = SYSTEM_PROMPT.formatted(today, today.getDayOfWeek(), ExtractionAgent.categoryTree(all));
		LlmSplit answer = llm.completeStructured(prompt, text, LlmSplit.class);
		Request request = check(answer, text, today, all.stream().map(Category::getName).toList());
		audit.record(userId, AGENT, "message:" + messageId, request, confidenceOf(request));
		return request;
	}

	/** How a friend was part of it, as the user said by tapping a button. */
	public enum Answered {
		SHARED, FOR_THEM, THEY_PAID, PAID_BACK
	}

	/**
	 * Reads a message after the user said how a friend was part of it. The model only finds the
	 * amount, the item and the names; who paid and who shared come from the user's answer.
	 *
	 * @param friends known friends the message names, in order
	 */
	public Request read(UUID userId, long messageId, String text, ZoneId zone, Answered how, List<String> friends) {
		LocalDate today = LocalDate.now(zone);
		List<Category> all = categories.findAllByOrderByIdAsc();
		String prompt = SYSTEM_PROMPT.formatted(today, today.getDayOfWeek(), ExtractionAgent.categoryTree(all));
		LlmSplit answer = shape(llm.completeStructured(prompt, text, LlmSplit.class), how, friends);
		Request request = check(answer, text, today, all.stream().map(Category::getName).toList());
		audit.record(userId, AGENT, "message:" + messageId, request, confidenceOf(request));
		return request;
	}

	/** The model's amounts and names, in the shape the user gave. */
	static LlmSplit shape(LlmSplit a, Answered how, List<String> friends) {
		if (a == null) {
			return null;
		}
		List<String> people = new ArrayList<>(friends);
		if (a.people() != null) {
			a.people().stream().filter(p -> people.stream().noneMatch(p::equalsIgnoreCase)).forEach(people::add);
		}
		String other = isMe(a.paidBy()) ? null : a.paidBy();
		String who = friends.isEmpty() ? java.util.stream.Stream.of(a.friend(), other)
			.filter(n -> name(n) != null).findFirst().orElse(people.isEmpty() ? null : people.getFirst())
				: friends.getFirst();
		people.removeIf(p -> name(p) == null);
		double sure = Math.max(confidence(a.confidence()), 0.9);
		return switch (how) {
			case SHARED -> new LlmSplit("SHARED", a.amount(), a.merchant(), a.date(), a.paymentMode(), a.category(),
					"me", people, a.parts(), true, a.myPart(), a.headcount(), null, sure);
			case FOR_THEM -> new LlmSplit("SHARED", a.amount(), a.merchant(), a.date(), a.paymentMode(), a.category(),
					"me", people, a.parts(), false, null, null, null, sure);
			case THEY_PAID -> new LlmSplit("SHARED", a.amount(), a.merchant(), a.date(), null, a.category(), who,
					List.of(), List.of(), true, null, null, null, sure);
			case PAID_BACK -> new LlmSplit("SETTLE", a.amount(), null, a.date(), a.paymentMode(), null, "me", null,
					null, null, null, null, who, sure);
		};
	}

	static Request check(LlmSplit a, String text, LocalDate today, List<String> categoryNames) {
		if (a == null || a.kind() == null) {
			return new Unclear(List.of("no answer"));
		}
		String kind = a.kind().trim().toUpperCase(Locale.ROOT);
		return switch (kind) {
			case "BALANCE" -> new Balances(name(a.friend()));
			case "SETTLE" -> settle(a, text, today);
			case "SHARED" -> bill(a, text, today, categoryNames);
			default -> new Unclear(List.of("kind " + kind));
		};
	}

	private static Request settle(LlmSplit a, String text, LocalDate today) {
		List<String> issues = new ArrayList<>();
		double confidence = confidence(a.confidence());
		String friend = name(a.friend());
		if (friend == null && a.people() != null && a.people().size() == 1) {
			friend = name(a.people().getFirst());
		}
		if (friend == null) {
			friend = isMe(a.paidBy()) ? null : name(a.paidBy());
		}
		if (friend == null) {
			return new Unclear(List.of("settle without a friend"));
		}
		BigDecimal amount = rupees(a.amount());
		if (a.amount() != null && amount == null) {
			issues.add("amount out of range");
			confidence = Math.min(confidence, 0.3);
		}
		if (amount != null && !ExtractionAgent.amountAppearsIn(amount, text)) {
			issues.add("amount not found in message");
			confidence = Math.min(confidence, 0.5);
		}
		boolean byMe = a.paidBy() == null || isMe(a.paidBy());
		return new Settle(friend, amount, byMe, date(a.date(), today, issues), confidence, List.copyOf(issues));
	}

	private static Request bill(LlmSplit a, String text, LocalDate today, List<String> categoryNames) {
		List<String> issues = new ArrayList<>();
		double confidence = confidence(a.confidence());

		BigDecimal total = rupees(a.amount());
		if (total == null) {
			return new Unclear(List.of("no amount"));
		}
		if (!ExtractionAgent.amountAppearsIn(total, text)) {
			issues.add("amount not found in message");
			confidence = Math.min(confidence, 0.5);
		}
		String paidBy = isMe(a.paidBy()) || a.paidBy() == null ? null : name(a.paidBy());
		if (a.paidBy() != null && !isMe(a.paidBy()) && paidBy == null) {
			issues.add("unreadable payer");
			confidence = Math.min(confidence, 0.4);
		}

		// One part per friend, in the order named; a stated part wins over an equal one.
		List<LlmSplit.Part> named = new ArrayList<>();
		if (a.people() != null) {
			a.people().forEach(n -> named.add(new LlmSplit.Part(n, null)));
		}
		if (a.parts() != null) {
			named.addAll(a.parts());
		}
		Map<String, BigDecimal> people = new LinkedHashMap<>();
		for (LlmSplit.Part p : named) {
			String friend = p == null ? null : name(p.name());
			if (friend == null) {
				continue;
			}
			BigDecimal part = rupees(p.amount());
			if (part != null && !ExtractionAgent.amountAppearsIn(part, text)) {
				// Worked out by the model ("Priya the rest"); SplitMath works it out from what was written.
				issues.add("unwritten part ignored");
				part = null;
			}
			String key = people.keySet().stream().filter(friend::equalsIgnoreCase).findFirst().orElse(friend);
			if (part != null || !people.containsKey(key)) {
				people.put(key, part); // null: an equal part
			}
		}
		List<SplitMath.Part> friends = people.entrySet().stream()
			.map(e -> new SplitMath.Part(e.getKey(), e.getValue()))
			.toList();

		BigDecimal myPart = rupees(a.myPart());
		if (myPart != null && !ExtractionAgent.amountAppearsIn(myPart, text)) {
			issues.add("unwritten part ignored");
			myPart = null; // an equal share, worked out by SplitMath
		}
		boolean meIncluded = a.meIncluded() == null || a.meIncluded() || myPart != null;
		int headcount = a.headcount() == null ? 0 : Math.clamp(a.headcount(), 0, 100);

		if (paidBy == null && friends.isEmpty()) {
			// Nobody else is named: the user's own expense, or a split nobody can be asked to pay back.
			if (headcount < 2 || !meIncluded) {
				return new Unclear(List.of("no friend named"));
			}
			issues.add("others not named");
		}
		if (paidBy != null && !meIncluded) {
			return new Unclear(List.of("a friend paid for others only"));
		}

		String merchant = a.merchant() == null || a.merchant().isBlank() ? null
				: a.merchant().trim().replaceAll("\\s+", " ");
		if (merchant != null && merchant.length() > 200) {
			merchant = merchant.substring(0, 200);
		}
		String category = categoryNames.stream()
			.filter(n -> n.equalsIgnoreCase(a.category() == null ? "" : a.category().trim()))
			.findFirst().orElse(null);
		PaymentMode mode = null;
		if (a.paymentMode() != null) {
			try {
				mode = PaymentMode.valueOf(a.paymentMode().trim().toUpperCase(Locale.ROOT));
			}
			catch (IllegalArgumentException e) {
				mode = null;
			}
		}
		return new Bill(total, merchant, date(a.date(), today, issues), mode, category, paidBy, meIncluded, myPart,
				friends, headcount, Math.round(confidence * 100) / 100.0, List.copyOf(issues));
	}

	/** A friend's name as it will be shown, or null when it is not a usable name. */
	static String name(String raw) {
		if (raw == null) {
			return null;
		}
		String n = raw.trim().replaceAll("\\s+", " ");
		if (!NAME.matcher(n).matches() || NOT_NAMES.contains(n.toLowerCase(Locale.ROOT))) {
			return null;
		}
		return Character.toUpperCase(n.charAt(0)) + n.substring(1);
	}

	private static boolean isMe(String who) {
		return who != null && NOT_NAMES.contains(who.trim().toLowerCase(Locale.ROOT));
	}

	private static BigDecimal rupees(Double value) {
		if (value == null || value <= 0 || value > ExtractionAgent.MAX_AMOUNT.doubleValue()) {
			return null;
		}
		return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
	}

	private static LocalDate date(String value, LocalDate today, List<String> issues) {
		if (value == null || value.isBlank()) {
			return today;
		}
		try {
			LocalDate d = LocalDate.parse(value.trim());
			if (d.isAfter(today)) {
				issues.add("future date");
				return today;
			}
			return d;
		}
		catch (DateTimeParseException e) {
			issues.add("unreadable date");
			return today;
		}
	}

	private static double confidence(Double value) {
		return value == null ? 0.5 : Math.max(0, Math.min(1, value));
	}

	private static double confidenceOf(Request request) {
		return switch (request) {
			case Bill b -> b.confidence();
			case Settle s -> s.confidence();
			case Balances b -> 1.0;
			case Unclear u -> 0.0;
		};
	}
}
