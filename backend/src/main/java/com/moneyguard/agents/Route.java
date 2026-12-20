package com.moneyguard.agents;

/**
 * The router's decision.
 *
 * @param command   set for {@link Intent#COMMAND}: for example help, undo or delete_data
 * @param decidedBy "rule" (no AI call) or "llm"
 */
public record Route(Intent intent, String command, double confidence, String decidedBy) {

	static Route rule(Intent intent) {
		return new Route(intent, null, 1.0, "rule");
	}

	static Route command(String command) {
		return new Route(Intent.COMMAND, command, 1.0, "rule");
	}
}
