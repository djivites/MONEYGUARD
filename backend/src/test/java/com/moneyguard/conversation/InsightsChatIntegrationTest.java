package com.moneyguard.conversation;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.IntegrationTest;
import com.moneyguard.agents.ExtractionAgent.LlmResult;
import com.moneyguard.agents.ExtractionAgent.LlmResult.Item;
import com.moneyguard.agents.QuestionAgent.LlmQuestion;
import com.moneyguard.messaging.MessageIngestService;
import com.moneyguard.testsupport.FakeLlm;
import com.moneyguard.testsupport.FakeSpeech;
import com.moneyguard.testsupport.Messages;
import com.moneyguard.testsupport.RecordingChannel;

/** Questions, budgets and the summary as a user meets them in the chat. */
@IntegrationTest
class InsightsChatIntegrationTest {

	@Autowired MessageIngestService ingest;
	@Autowired RecordingChannel channel;
	@Autowired FakeLlm llm;
	@Autowired FakeSpeech speech;

	private final String today = LocalDate.now(ZoneId.of("Asia/Kolkata")).toString();
	private String chat;

	@BeforeEach
	void setUp() {
		llm.reset();
		chat = Messages.newChatId();
		ingest.ingest(Messages.text(chat, "hi"));
		channel.clear();
	}

	@Test
	void aQuestionIsAnsweredFromTheDatabaseAndTheAiNeverSeesTheAmounts() {
		spend("lunch", 250, "Eating out");
		llm.calls.clear();
		question("TOTAL", "Food", null);

		assertThat(send("how much did I spend on food today?"))
			.isEqualTo("You spent ₹250 on Food today, in 1 expense.");
		assertThat(llm.calls).singleElement()
			.satisfies(c -> assertThat(c.system() + c.user()).doesNotContain("250"));
	}

	@Test
	void aFollowUpQuestionKnowsTheOneBefore() {
		question("TOTAL", "Food", null);
		send("how much did I spend on food today?");
		question("TOTAL", "Food", "Swiggy");
		send("what about Swiggy?");
		assertThat(llm.calls.getLast().user()).startsWith("Previous plan: kind=TOTAL").contains("category=Food")
			.endsWith("Question: what about Swiggy?");
	}

	@Test
	void otherQuestionsGetExamples() {
		question("OTHER", null, null);
		assertThat(send("which shares should I buy?")).startsWith("I can only answer questions about the expenses");
	}

	@Test
	void budgetsAreSetShownChangedAndRemovedWithoutAi() {
		assertThat(send("budget")).contains("no budgets yet");
		assertThat(send("set my food budget to 5,000"))
			.isEqualTo("🎯 Food budget set to ₹5,000 a month. Spent so far this month: ₹0 (0%).");
		send("monthly budget 20k");
		send("food budget ₹6000");
		assertThat(send("am I within my budget?")).contains("• Food: ₹0 of ₹6,000 (0%)\n• Total: ₹0 of ₹20,000 (0%)");
		assertThat(send("remove food budget")).isEqualTo("🗑️ Removed your Food budget.");
		assertThat(send("remove food budget")).isEqualTo("You have no Food budget.");
		assertThat(send("budget")).doesNotContain("Food:");
		assertThat(llm.calls).isEmpty();
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "petrol budget 3000 per month | Fuel budget set to ₹3,000",
			"1.5 lakh budget | Total budget set to ₹1,50,000", "budget for eating out rs. 2500 | Eating out budget set to ₹2,500",
			"khane ka budget 4000 rakho | Food budget set to ₹4,000", "मेरा बजट 9000 | Categories:" })
	void understandsEverydayWording(String message, String expected) {
		assertThat(send(message)).contains(expected);
	}

	@ParameterizedTest
	@ValueSource(strings = { "swiggy budget 2000", "budget hotel 800", "food budget 0", "food budget 5000 6000" })
	void asksInsteadOfGuessing(String message) {
		assertThat(send(message)).contains("I can set a budget for everything");
		assertThat(send("budget")).contains("no budgets yet");
	}

	@Test
	void nearingABudgetIsMentionedOnceAndBeingOverItEveryTime() {
		send("food budget 1000");
		assertThat(spend("lunch", 700, "Eating out")).doesNotContain("budget");
		assertThat(spend("dinner", 150, "Eating out"))
			.endsWith("\n⚠️ 85% of your Food budget used, ₹150 left this month.");
		assertThat(spend("chai", 50, "Tea and snacks")).doesNotContain("budget");
		assertThat(spend("auto", 900, "Cab and auto")).doesNotContain("budget");
		assertThat(spend("dinner", 200, "Eating out")).endsWith("\n🚨 Over your Food budget: ₹1,100 of ₹1,000 this month.");
		assertThat(spend("dinner", 200, "Eating out")).endsWith("\n🚨 Over your Food budget: ₹1,300 of ₹1,000 this month.");
		assertThat(spend("auto", 50, "Cab and auto")).doesNotContain("budget");
	}

	@Test
	void aBudgetThatIsAlreadyExceededSaysSo() {
		spend("biryani", 620, "Eating out");
		assertThat(send("food budget 400")).endsWith("₹620 (155%).\n🚨 You're already over it.");
		assertThat(spend("lunch", 100, "Eating out")).endsWith("\n🚨 Over your Food budget: ₹720 of ₹400 this month.");
	}

	@Test
	void aSpokenExpenseWarnsWhenItIsSaved() {
		send("monthly budget 100");
		llm.answer(LlmResult.class, new LlmResult(List.of(new Item(90.0, null, "lunch", null, null, null, 0.95))));
		speech.hears = "lunch 90";
		ingest.ingest(Messages.voice(chat, 3));
		RecordingChannel.Sent ask = channel.last();
		ingest.ingest(Messages.tap(chat, ask.buttonIds().get(ask.buttonTitles().indexOf("✅ Save")), ask.ref()));
		assertThat(channel.edited.getLast().text()).contains("⚠️ 90% of your total budget used, ₹10 left");
	}

	@Test
	void theSummaryCanBeAskedForAnytime() {
		assertThat(send("summary")).isEqualTo(Replies.NOTHING_THIS_WEEK);
		spend("lunch", 250, "Eating out");
		assertThat(send("summary")).startsWith("📊 Your week, ").contains("You spent ₹250 in 1 expense.");
	}

	private String send(String text) {
		ingest.ingest(Messages.text(chat, text));
		return channel.last().text();
	}

	private String spend(String what, int amount, String category) {
		llm.answer(LlmResult.class,
				new LlmResult(List.of(new Item((double) amount, null, what, null, null, category, 0.95))));
		return send(what + " " + amount);
	}

	private void question(String kind, String category, String merchant) {
		llm.answer(LlmQuestion.class, new LlmQuestion(kind, today, today, null, null, category, merchant, null, null));
	}
}
