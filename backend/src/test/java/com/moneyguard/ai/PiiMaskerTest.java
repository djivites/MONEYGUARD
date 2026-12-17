package com.moneyguard.ai;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PiiMaskerTest {

	private final PiiMasker masker = new PiiMasker();

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"paid 500 to ravi@okicici                 | paid 500 to [upi-id]",
			"mail me at a.b@gmail.com                 | mail me at [email]",
			"card 4111 1111 1111 1111 swiped for 999  | card [card] swiped for 999",
			"aadhaar 1234 5678 9012                   | aadhaar [aadhaar]",
			"call 9876543210 about the 250 bill       | call [phone] about the 250 bill",
			"call +91 98765 43210 now                 | call [phone] now",
			"sent from a/c 123456789012345 rs 2000    | sent from a/c [account] rs 2000",
			"PAN ABCDE1234F                           | PAN [pan]"
	})
	void masksIdentifiers(String input, String expected) {
		assertThat(masker.mask(input.strip())).isEqualTo(expected.strip());
	}

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = {
			"spent 250 on lunch",
			"auto 80, tea 20",
			"rent 15000 paid",
			"1,50,000 for the bike",
			"swiggy 349.50 upi"
	})
	void leavesAmountsAlone(String input) {
		assertThat(masker.mask(input)).isEqualTo(input);
	}
}
