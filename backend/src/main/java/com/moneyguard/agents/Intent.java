package com.moneyguard.agents;

/** What a text message wants. */
public enum Intent {
	/** Logs one or more expenses: "spent 250 on lunch", "auto 80, tea 20". */
	EXPENSE,
	/** Asks about spending: "how much on food this month?". */
	QUESTION,
	/** Sets, shows or removes a budget: "food budget 5000", "budget". */
	BUDGET,
	/** Money shared with friends: "lunch 1200 split with Rahul", "paid Rahul 300", "who owes me?". */
	SPLIT,
	/** Fixes the last entry: "no, it was 300". */
	CORRECTION,
	/** A fixed command such as help, undo or delete my data. */
	COMMAND,
	GREETING,
	OTHER
}
