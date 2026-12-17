package com.moneyguard.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.moneyguard.config.MoneyGuardProperties;

class IdentifierHasherTest {

	private final IdentifierHasher hasher = hasherWithSecret("test-secret");

	@Test
	void sameNumberInDifferentFormatsHashesTheSame() {
		assertThat(hasher.hash("+91 98765-43210")).isEqualTo(hasher.hash("919876543210"));
	}

	@Test
	void hashIsHexAndHidesTheNumber() {
		String hash = hasher.hash("919876543210");
		assertThat(hash).hasSize(64).matches("[0-9a-f]+").doesNotContain("9876543210");
	}

	@Test
	void differentSecretsGiveDifferentHashes() {
		assertThat(hasherWithSecret("other").hash("919876543210")).isNotEqualTo(hasher.hash("919876543210"));
	}

	@Test
	void rejectsBlankInputAndBlankSecret() {
		assertThatThrownBy(() -> hasher.hash(" ")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> hasherWithSecret("")).isInstanceOf(IllegalStateException.class);
	}

	private static IdentifierHasher hasherWithSecret(String secret) {
		return new IdentifierHasher(new MoneyGuardProperties(
				new MoneyGuardProperties.Hashing(secret), null, null, null, null));
	}
}
