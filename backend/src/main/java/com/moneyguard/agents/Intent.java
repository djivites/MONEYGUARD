package com.moneyguard.agents;

/** What a text message wants. */
public enum Intent {
	/** Logs one or more expenses: "spent 250 on lunch", "auto 80, tea 20". */
	EXPENSE,
	/** Asks about spending: "how much on food this month?" (answered in Phase 5). */
	QUESTION,
	/** Fixes the last entry: "no, it was 300". */
	CORRECTION,
	/** A fixed command such as help, undo or delete my data. */
	COMMAND,
	GREETING,
	OTHER
}
