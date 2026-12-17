package com.moneyguard.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Base64;

import org.junit.jupiter.api.Test;

import com.moneyguard.config.MoneyGuardProperties;

class FieldEncryptorTest {

	private static final String KEY_A = Base64.getEncoder().encodeToString(new byte[32]);
	private static final String KEY_B = Base64.getEncoder().encodeToString("b".repeat(32).getBytes());

	private final FieldEncryptor encryptor = encryptorWith(KEY_A);

	@Test
	void roundTripsAndHidesThePlainText() {
		String stored = encryptor.encrypt("123456789");
		assertThat(stored).startsWith("v1:").doesNotContain("123456789");
		assertThat(encryptor.decrypt(stored)).isEqualTo("123456789");
	}

	@Test
	void sameValueEncryptsDifferentlyEachTime() {
		assertThat(encryptor.encrypt("42")).isNotEqualTo(encryptor.encrypt("42"));
	}

	@Test
	void wrongKeyOrTamperingFails() {
		String stored = encryptor.encrypt("42");
		assertThatThrownBy(() -> encryptorWith(KEY_B).decrypt(stored)).isInstanceOf(IllegalStateException.class);

		char last = stored.charAt(stored.length() - 2);
		String tampered = stored.substring(0, stored.length() - 2) + (last == 'A' ? 'B' : 'A') + stored.charAt(stored.length() - 1);
		assertThatThrownBy(() -> encryptor.decrypt(tampered)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void nullStaysNull() {
		assertThat(encryptor.encrypt(null)).isNull();
		assertThat(encryptor.decrypt(null)).isNull();
	}

	@Test
	void rejectsMissingOrShortKeys() {
		assertThatThrownBy(() -> encryptorWith("")).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> encryptorWith(Base64.getEncoder().encodeToString(new byte[16])))
			.isInstanceOf(IllegalStateException.class);
	}

	private static FieldEncryptor encryptorWith(String key) {
		return new FieldEncryptor(new MoneyGuardProperties(null, new MoneyGuardProperties.Encryption(key),
				null, null, null));
	}
}
