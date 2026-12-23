package com.moneyguard.agents;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.moneyguard.ai.LlmProvider;
import com.moneyguard.audit.AuditService;

/**
 * Decides what a text message is: an expense, a question, a correction, a command or a greeting
 * (PRD section 7). Clear cases are decided by rules at no cost; only unclear text goes to the
 * LLM. Every decision is audited.
 */
@Component
public class RouterAgent {

	static final String AGENT = "router";

	private static final Map<String, String> COMMANDS = Map.ofEntries(
			Map.entry("/start", "help"), Map.entry("/help", "help"), Map.entry("help", "help"),
			Map.entry("/login", "login"), Map.entry("login", "login"), Map.entry("log in", "login"),
			Map.entry("dashboard", "login"), Map.entry("/dashboard", "login"),
			Map.entry("summary", "summary"), Map.entry("/summary", "summary"),
			Map.entry("weekly", "summary"), Map.entry("weekly summary", "summary"),
			Map.entry("weekly on", "weekly_on"), Map.entry("weekly off", "weekly_off"),
			Map.entry("stop weekly", "weekly_off"),
			Map.entry("undo", "undo"), Map.entry("/undo", "undo"),
			Map.entry("delete my data", "delete_data"), Map.entry("/deletemydata", "delete_data"),
			Map.entry("delete all my data", "delete_data"));

	private static final Pattern GREETING = Pattern.compile(
			"^(hi+|hello|hey|hii+|namaste|namaskar|good (morning|afternoon|evening)|thanks|thank you|ok|okay)[!. ]*$");
	/**
	 * Money between friends. Checked before questions, so "how much do I owe Rahul?" is about friends.
	 * "with" alone is not enough: "lunch with mom 300" is an ordinary expense.
	 */
	private static final Pattern SPLIT = Pattern.compile(".*(\\b(split|splitting|shared|owes?|owed|owing|lent|lend|"
			+ "borrowed|settle|settled|settling|udhaar|udhar|udhari|baant|baanta|baanto|hisaab|hisab)\\b"
			+ "|\\bpaid (me|us|back|for (me|us|everyone|all|both|him|her|them))\\b|\\bfor (me|us)\\b"
			+ "|\\b(gave|returned|sent) (me|back)\\b|\\bpaid \\p{L}+ back\\b|\\bmere liye\\b|\\bhamare liye\\b"
			+ "|\\bhumare liye\\b|\\bwho owes\\b|\\bways\\b).*");
	/** "Rahul paid 80 for auto": someone other than the user paid. */
	private static final Pattern FRIEND_PAID = Pattern.compile(
			"^(?!(i|maine|main|mai|we|hum|humne|my|me)\\b)\\p{L}+ (paid|covered|ne\\b.*\\b(diya|diye|pay kiya|paise diye|bhara|bhare))\\b.*");
	private static final Pattern BUDGET = Pattern.compile(".*(\\b(budgets?)\\b|बजट).*");
	private static final Pattern CORRECTION = Pattern.compile(
			"^(no|nope|nahi|wrong|galat|actually|change|correct|edit|not)\\b.*");
	private static final Pattern QUESTION = Pattern.compile(
			"^(how|what|when|where|which|show|list|kitna|kitne|kya|kab|total|compare|biggest|largest|average|did i|do i|am i)\\b.*");
	/** "that was 300 not 250", "make it 300 instead of 250", "300 nahi 250". */
	private static final Pattern REPLACES_AMOUNT = Pattern.compile(
			".*\\d.*(\\b(not|nahi|instead of)|नहीं|नही)\\s+(rs\\.?\\s*|₹\\s*)?\\d.*");
	/** Voice notes arrive in Hindi script. Java's \\b does not know Hindi letters, so it is not used here. */
	private static final Pattern CORRECTION_HINDI = Pattern.compile("^(नहीं|नही|गलत|ग़लत)(?=[\\s,।]|$).*");
	private static final Pattern QUESTION_HINDI = Pattern.compile(".*(कितना|कितने|कितनी).*|^(क्या|कब|कहाँ|कहां)\\s.*");
	private static final Pattern HAS_DIGIT = Pattern.compile("\\d");

	static final String SYSTEM_PROMPT = """
			You classify one chat message sent to an expense-tracking bot in India. Messages may be
			English, Hindi or Hinglish. Choose one intent:
			- EXPENSE: the user reports money they spent (amounts may be words, e.g. "do sau", "fifty").
			- QUESTION: the user asks about their spending.
			- SPLIT: money shared with friends: a split bill, a friend paying for the user, paying
			  someone back, or who owes whom.
			- CORRECTION: the user fixes a previously logged expense.
			- GREETING: hello, thanks or small talk.
			- OTHER: anything else.
			Give confidence from 0 to 1.""";

	public record LlmDecision(String intent, double confidence) {
	}

	private final LlmProvider llm;
	private final AuditService audit;

	public RouterAgent(LlmProvider llm, AuditService audit) {
		this.llm = llm;
		this.audit = audit;
	}

	public Route route(UUID userId, long messageId, String text) {
		return route(userId, messageId, text, List.of());
	}

	/**
	 * @param friends names of the user's friends: a message that names one ("paid Rahul 300") is
	 *                about friends, which the words alone could not tell from paying a shop
	 */
	public Route route(UUID userId, long messageId, String text, Collection<String> friends) {
		Route route = byRules(text, friends);
		if (route == null) {
			route = byLlm(text);
		}
		audit.record(userId, AGENT, "message:" + messageId, route, route.confidence());
		return route;
	}

	/** Returns null when the rules cannot tell. */
	static Route byRules(String text) {
		return byRules(text, List.of());
	}

	static Route byRules(String text, Collection<String> friends) {
		String t = text == null ? "" : text.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
		if (t.isEmpty()) {
			return Route.rule(Intent.OTHER);
		}
		String command = COMMANDS.get(t.replaceAll("[!.]+$", ""));
		if (command != null) {
			return Route.command(command);
		}
		if (GREETING.matcher(t).matches()) {
			return Route.rule(Intent.GREETING);
		}
		if (SPLIT.matcher(t).matches() || FRIEND_PAID.matcher(t).matches() || namesFriend(t, friends)) {
			return Route.rule(Intent.SPLIT);
		}
		if (BUDGET.matcher(t).matches()) {
			return Route.rule(Intent.BUDGET);
		}
		if (t.endsWith("?") || QUESTION.matcher(t).matches() || QUESTION_HINDI.matcher(t).matches()) {
			return Route.rule(Intent.QUESTION);
		}
		if (CORRECTION.matcher(t).matches() || CORRECTION_HINDI.matcher(t).matches()
				|| REPLACES_AMOUNT.matcher(t).matches()) {
			return Route.rule(Intent.CORRECTION);
		}
		if (HAS_DIGIT.matcher(t).find()) {
			return Route.rule(Intent.EXPENSE);
		}
		return null;
	}

	/** True when a whole word of the message is the first name of one of the friends. */
	static boolean namesFriend(String text, Collection<String> friends) {
		if (friends.isEmpty()) {
			return false;
		}
		List<String> words = List.of(text.split("[^\\p{L}\\p{M}]+"));
		return friends.stream()
			.map(f -> f.trim().toLowerCase(Locale.ROOT).split("\\s+")[0])
			.anyMatch(words::contains);
	}

	private Route byLlm(String text) {
		LlmDecision decision = llm.completeStructured(SYSTEM_PROMPT, text, LlmDecision.class);
		Intent intent;
		try {
			intent = Intent.valueOf(decision.intent().trim().toUpperCase(Locale.ROOT));
		}
		catch (RuntimeException e) {
			intent = Intent.OTHER;
		}
		if (intent == Intent.COMMAND) {
			intent = Intent.OTHER; // commands are only ever recognized by rules
		}
		return new Route(intent, null, Math.max(0, Math.min(1, decision.confidence())), "llm");
	}
}
