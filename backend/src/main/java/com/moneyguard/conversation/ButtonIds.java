package com.moneyguard.conversation;

/**
 * Builds and reads the ids carried by reply buttons (Telegram allows 64 bytes).
 * Format: {@code action:target[:categoryId]} where target is {@code t<transaction uuid>} for a
 * saved expense, {@code d<token>} for a draft awaiting confirmation, or {@code g<uuid>} for what one
 * message wrote about friends.
 */
final class ButtonIds {

	static final String UNDO = "u";
	static final String SAVE = "s";
	static final String CANCEL = "x";
	static final String CHANGE_AMOUNT = "a";
	static final String CHOOSE_CATEGORY = "c";
	static final String PICK_PARENT = "p";
	static final String SET_CATEGORY = "t";
	static final String DELETE_DATA = "dd";
	/** "How was Kevin part of this?": {@code k:<choice>}; the message itself waits in {@link SplitFollowUp}. */
	static final String FRIEND_QUESTION = "k";
	static final String DELETE_YES = "dd:yes";
	static final String DELETE_NO = "dd:no";

	private ButtonIds() {
	}

	/** A parsed button id. {@code kind} is 't' (saved transaction) or 'd' (draft). */
	record Parsed(String action, char kind, String id, Long categoryId) {
	}

	static String transaction(java.util.UUID id) {
		return "t" + id;
	}

	/** The ledger lines one message wrote about friends, undone together. */
	static String friendGroup(java.util.UUID group) {
		return "g" + group;
	}

	static String draft(String token) {
		return "d" + token;
	}

	static String of(String action, String target) {
		return action + ":" + target;
	}

	static String of(String action, String target, long categoryId) {
		return action + ":" + target + ":" + categoryId;
	}

	static Parsed parse(String data) {
		if (data == null) {
			return null;
		}
		String[] parts = data.split(":");
		if (parts.length < 2 || parts[1].length() < 2) {
			return null;
		}
		Long categoryId = null;
		if (parts.length >= 3) {
			try {
				categoryId = Long.parseLong(parts[2]);
			}
			catch (NumberFormatException e) {
				return null;
			}
		}
		return new Parsed(parts[0], parts[1].charAt(0), parts[1].substring(1), categoryId);
	}
}
