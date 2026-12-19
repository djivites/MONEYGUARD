package com.moneyguard.live;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.moneyguard.agents.ExtractedExpense;
import com.moneyguard.agents.ExtractionAgent;
import com.moneyguard.agents.Intent;
import com.moneyguard.agents.RouterAgent;
import com.moneyguard.messaging.MediaFile;
import com.moneyguard.speech.SpeechToText;
import com.moneyguard.users.User;
import com.moneyguard.users.UserRepository;

/** Phase 3 exit check: noisy voice notes are heard with the right amounts, well within 20 seconds. */
@LiveTest
class VoiceAccuracyLiveTest {

	/** Each of these also costs one Groq request, and the free plan has few. */
	private static final List<String> WHOLE_WAY = List.of("00n.ogg", "01n.ogg", "06n.ogg", "11n.ogg", "14n.ogg", "17n.ogg");

	@Autowired SpeechToText speech;
	@Autowired RouterAgent router;
	@Autowired ExtractionAgent extraction;
	@Autowired UserRepository users;

	record Note(String file, List<BigDecimal> amounts, String said) {
	}

	@Test
	void amountsAreHeardCorrectly() throws IOException {
		List<String> wrong = new ArrayList<>();
		List<Note> notes = notes();
		for (Note note : notes) {
			String text = speech.transcribe(audio(note)).text();
			List<BigDecimal> heard = Pattern.compile("\\d[\\d,]*").matcher(text).results()
				.map(m -> new BigDecimal(m.group().replace(",", ""))).sorted().toList();
			System.out.println(note.file() + " " + text);
			// Some amounts come back in words ("four hundred and ten"); then the whole sentence must match.
			boolean right = heard.isEmpty() ? letters(text).equals(letters(note.said())) : heard.equals(note.amounts());
			if (!right) {
				wrong.add(note.said() + " -> " + text);
			}
		}
		assertThat(wrong).as("misheard of " + notes.size()).hasSizeLessThanOrEqualTo(notes.size() / 10);
	}

	@Test
	void notesBecomeTheRightExpensesInTime() throws IOException {
		UUID user = users.save(new User()).getId();
		for (Note note : notes()) {
			if (!WHOLE_WAY.contains(note.file())) {
				continue;
			}
			Instant start = Instant.now();
			String text = speech.transcribe(audio(note)).text().replaceAll("[?।.\\s]+$", "");
			assertThat(router.route(user, 1, text).intent()).as(text).isEqualTo(Intent.EXPENSE);
			List<ExtractedExpense> found = extraction.extract(user, 1, text, ZoneId.of("Asia/Kolkata"));
			Duration took = Duration.between(start, Instant.now());
			System.out.println(took.toMillis() + " ms: " + text + " -> " + found);

			assertThat(found.stream().map(e -> e.amount().stripTrailingZeros()).sorted().toList()).as(text)
				.isEqualTo(note.amounts().stream().map(BigDecimal::stripTrailingZeros).toList());
			assertThat(found).allSatisfy(e -> assertThat(e.merchant()).matches("[\\p{ASCII}]+"));
			assertThat(took).isLessThan(Duration.ofSeconds(20));
		}
	}

	private static String letters(String text) {
		return text.toLowerCase().replaceAll("[^\\p{L}\\p{M}]+", " ").trim();
	}

	private static MediaFile audio(Note note) throws IOException {
		try (InputStream in = VoiceAccuracyLiveTest.class.getResourceAsStream("/eval/voice/" + note.file())) {
			return new MediaFile(in.readAllBytes(), "audio/ogg");
		}
	}

	private static List<Note> notes() throws IOException {
		try (InputStream in = VoiceAccuracyLiveTest.class.getResourceAsStream("/eval/voice-notes.tsv")) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().filter(l -> !l.startsWith("#"))
				.map(l -> l.split("\t"))
				.map(c -> new Note(c[0], Arrays.stream(c[1].split(";")).map(BigDecimal::new).sorted().toList(), c[2]))
				.toList();
		}
	}
}
