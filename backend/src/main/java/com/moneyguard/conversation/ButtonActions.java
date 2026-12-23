package com.moneyguard.conversation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.moneyguard.agents.CategorizerAgent;
import com.moneyguard.budgets.BudgetService;
import com.moneyguard.categories.Category;
import com.moneyguard.categories.CategoryRepository;
import com.moneyguard.friends.FriendLedger;
import com.moneyguard.messaging.IncomingMessage.ButtonPress;
import com.moneyguard.messaging.MessageHandler.Context;
import com.moneyguard.messaging.MessagingChannel;
import com.moneyguard.messaging.ReplyButton;
import com.moneyguard.transactions.ExpenseService;
import com.moneyguard.transactions.ExpenseView;
import com.moneyguard.users.AccountDeletionService;
import com.moneyguard.users.User;

/**
 * Handles taps on reply buttons: undo, save or cancel a draft, change its amount, and the two-step
 * category picker (FR-6, FR-7). The tapped message is edited in place, so the chat stays tidy. Every action is
 * checked against the tapping user.
 */
@Component
class ButtonActions {

	static final String EXPIRED = "⌛ This has expired. Please send the expense again.";

	private final MessagingChannel channel;
	private final ExpenseService expenses;
	private final PendingExpenseStore drafts;
	private final CategoryRepository categories;
	private final CategorizerAgent categorizer;
	private final AccountDeletionService deletion;
	private final AmountCorrection amounts;
	private final BudgetService budgets;
	private final FriendLedger ledger;

	ButtonActions(MessagingChannel channel, ExpenseService expenses, PendingExpenseStore drafts,
			CategoryRepository categories, CategorizerAgent categorizer, AccountDeletionService deletion,
			AmountCorrection amounts, BudgetService budgets, FriendLedger ledger) {
		this.channel = channel;
		this.ledger = ledger;
		this.expenses = expenses;
		this.drafts = drafts;
		this.categories = categories;
		this.categorizer = categorizer;
		this.deletion = deletion;
		this.amounts = amounts;
		this.budgets = budgets;
	}

	void handle(Context context, User user) {
		ButtonPress press = context.message().button();
		String toast = null;
		try {
			toast = act(context, user, press);
		}
		finally {
			channel.acknowledge(press.interactionId(), toast);
		}
	}

	/** Undo of what one message wrote about friends (a settlement, or a bill the user had no share of). */
	private String undoFriends(User user, String chat, String ref, ButtonIds.Parsed button) {
		UUID group;
		try {
			group = UUID.fromString(button.id());
		}
		catch (IllegalArgumentException e) {
			return "That button no longer works.";
		}
		if (!ButtonIds.UNDO.equals(button.action())) {
			return "That button no longer works.";
		}
		boolean removed = ledger.undo(user.getId(), group);
		channel.edit(chat, ref, removed ? "↩️ Removed. Nothing changed between you and your friends."
				: "↩️ This was already removed.", List.of());
		return removed ? "Removed" : null;
	}

	/** Performs the action and returns a short toast for the user, or null. */
	private String act(Context context, User user, ButtonPress press) {
		String chat = context.message().senderId();
		String ref = press.messageRef();
		LocalDate today = LocalDate.now(ConversationService.zoneOf(user));
		if (ButtonIds.DELETE_YES.equals(press.data())) {
			channel.edit(chat, ref, Replies.DELETED, List.of());
			deletion.deleteEverything(user.getId());
			return null;
		}
		if (ButtonIds.DELETE_NO.equals(press.data())) {
			channel.edit(chat, ref, Replies.KEPT, List.of());
			return null;
		}
		ButtonIds.Parsed button = ButtonIds.parse(press.data());
		if (button == null) {
			return "That button no longer works.";
		}
		if (button.kind() == 'g') {
			return undoFriends(user, chat, ref, button);
		}
		boolean isDraft = button.kind() == 'd';
		Optional<ExpenseView> saved = isDraft ? Optional.empty() : findTransaction(user.getId(), button.id());
		Optional<PendingExpense> draft = isDraft
				? drafts.find(button.id()).filter(d -> d.userId().equals(user.getId()))
				: Optional.empty();
		if (saved.isEmpty() && draft.isEmpty()) {
			channel.edit(chat, ref, isDraft ? EXPIRED : "↩️ This entry was already removed.", List.of());
			return null;
		}
		String target = isDraft ? ButtonIds.draft(button.id()) : ButtonIds.transaction(saved.get().id());

		switch (button.action()) {
			case ButtonIds.UNDO -> {
				ExpenseView removed = expenses.undo(user.getId(), saved.orElseThrow().id()).orElseThrow();
				channel.edit(chat, ref, Replies.removed(removed.amount(), removed.currency(), removed.merchant()),
						List.of());
				return "Removed";
			}
			case ButtonIds.SAVE -> {
				PendingExpense d = draft.orElseThrow();
				ExpenseView view = expenses.record(user.getId(), new ExpenseService.NewExpense(d.amount(),
						d.currency(), d.merchant(), d.date(), d.paymentMode(), d.confidence()),
						categories.findById(d.categoryId()).orElse(null), d.messageId());
				drafts.delete(d.token());
				channel.edit(chat, ref, savedText(user, view, today), ConversationService.savedButtons(view.id()));
				return "Saved";
			}
			case ButtonIds.CANCEL -> {
				drafts.delete(draft.orElseThrow().token());
				channel.edit(chat, ref, "❌ Not saved.", List.of());
				return null;
			}
			case ButtonIds.CHANGE_AMOUNT -> {
				amounts.ask(chat, ref, draft.orElseThrow(), today);
				return null;
			}
			case ButtonIds.CHOOSE_CATEGORY -> {
				channel.edit(chat, ref, "Pick a category for " + summary(saved, draft, today) + ":",
						grid(categories.findByParentIsNullOrderByIdAsc(), c -> ButtonIds.of(ButtonIds.PICK_PARENT,
								target, c.getId()), c -> c.getName()));
				return null;
			}
			case ButtonIds.PICK_PARENT -> {
				Category parent = categories.findById(button.categoryId()).orElse(null);
				if (parent == null) {
					return "That category no longer exists.";
				}
				List<Category> children = categories.findByParent_IdOrderByIdAsc(parent.getId());
				if (children.isEmpty()) {
					return setCategory(user, chat, ref, saved, draft, parent, today);
				}
				List<List<ReplyButton>> rows = new ArrayList<>(grid(children,
						c -> ButtonIds.of(ButtonIds.SET_CATEGORY, target, c.getId()), Category::getName));
				rows.add(List.of(new ReplyButton(ButtonIds.of(ButtonIds.SET_CATEGORY, target, parent.getId()),
						"Just " + parent.getName())));
				channel.edit(chat, ref, parent.getName() + ": which one?", rows);
				return null;
			}
			case ButtonIds.SET_CATEGORY -> {
				Category chosen = categories.findById(button.categoryId()).orElse(null);
				return chosen == null ? "That category no longer exists."
						: setCategory(user, chat, ref, saved, draft, chosen, today);
			}
			default -> {
				return "That button no longer works.";
			}
		}
	}

	private String setCategory(User user, String chat, String ref, Optional<ExpenseView> saved,
			Optional<PendingExpense> draft, Category category, LocalDate today) {
		if (saved.isPresent()) {
			ExpenseView view = expenses.changeCategory(user.getId(), saved.get().id(), category).orElseThrow();
			categorizer.learn(user.getId(), view.merchant(), category);
			channel.edit(chat, ref, savedText(user, view, today), ConversationService.savedButtons(view.id()));
		}
		else {
			PendingExpense updated = draft.orElseThrow().withCategory(category.getId());
			drafts.save(updated);
			categorizer.learn(user.getId(), updated.merchant(), category);
			channel.edit(chat, ref, Replies.confirm(updated.amount(), updated.currency(), updated.merchant(),
					category.getName(), updated.date(), updated.paymentMode(), today),
					ConversationService.draftButtons(updated.token()));
		}
		return "Category updated. I'll remember it.";
	}

	private Optional<ExpenseView> findTransaction(UUID userId, String id) {
		try {
			return expenses.find(userId, UUID.fromString(id));
		}
		catch (IllegalArgumentException e) {
			return Optional.empty();
		}
	}

	private String savedText(User user, ExpenseView v, LocalDate today) {
		return Replies.saved(v.amount(), v.currency(), v.merchant(), v.category(), v.date(), v.paymentMode(), today)
				+ budgets.warnings(user.getId(), v, today);
	}

	private static String summary(Optional<ExpenseView> saved, Optional<PendingExpense> draft, LocalDate today) {
		if (saved.isPresent()) {
			ExpenseView v = saved.get();
			return Replies.line(v.amount(), v.currency(), v.merchant(), null, v.date(), null, today);
		}
		PendingExpense d = draft.orElseThrow();
		return Replies.line(d.amount(), d.currency(), d.merchant(), null, d.date(), null, today);
	}

	/** Two buttons per row. */
	private static List<List<ReplyButton>> grid(List<Category> items,
			java.util.function.Function<Category, String> id, java.util.function.Function<Category, String> title) {
		List<List<ReplyButton>> rows = new ArrayList<>();
		for (int i = 0; i < items.size(); i += 2) {
			List<ReplyButton> row = new ArrayList<>();
			for (Category c : items.subList(i, Math.min(i + 2, items.size()))) {
				row.add(new ReplyButton(id.apply(c), title.apply(c)));
			}
			rows.add(row);
		}
		return rows;
	}
}
