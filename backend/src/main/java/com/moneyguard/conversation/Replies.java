package com.moneyguard.conversation;

/** The bot's wording, kept in one place so replies stay short and consistent. */
final class Replies {

	private Replies() {
	}

	static String welcome(String name) {
		String hello = name == null || name.isBlank() ? "Hi!" : "Hi " + name + "!";
		return hello + " I'm MoneyGuard 👋\n"
				+ "Tell me what you spend, like \"spent 250 on lunch\" or \"auto 80, tea 20\", and I'll log it.\n\n"
				+ "🔒 Privacy: I keep only your expenses and an encrypted copy of this chat's id. "
				+ "An AI service reads your messages with personal details (phone, account, card numbers) hidden. "
				+ "Send \"delete my data\" anytime to erase everything. By continuing you agree to this.";
	}

	static final String NOT_YET = "Got it. Expense logging is being set up; it will be ready soon.";
}
