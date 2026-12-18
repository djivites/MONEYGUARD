package com.moneyguard.common;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

import com.moneyguard.config.MoneyGuardProperties;

/**
 * AES-256-GCM encryption for sensitive columns (PRD section 12: encrypt data at rest).
 * Each value gets a fresh random IV; the stored form is {@code v1:base64(iv + ciphertext)}.
 * GCM also detects tampering: a modified value fails to decrypt.
 */
@Component
public class FieldEncryptor {

	private static final String PREFIX = "v1:";
	private static final int IV_BYTES = 12;
	private static final int TAG_BITS = 128;

	private final SecretKey key;
	private final SecureRandom random = new SecureRandom();

	public FieldEncryptor(MoneyGuardProperties properties) {
		String encoded = properties.encryption() == null ? null : properties.encryption().key();
		if (encoded == null || encoded.isBlank()) {
			throw new IllegalStateException("MONEYGUARD_ENCRYPTION_KEY must be set (openssl rand -base64 32)");
		}
		byte[] bytes;
		try {
			bytes = Base64.getDecoder().decode(encoded.trim());
		}
		catch (IllegalArgumentException e) {
			throw new IllegalStateException("MONEYGUARD_ENCRYPTION_KEY must be base64", e);
		}
		if (bytes.length != 32) {
			throw new IllegalStateException("MONEYGUARD_ENCRYPTION_KEY must decode to 32 bytes");
		}
		this.key = new SecretKeySpec(bytes, "AES");
	}

	public String encrypt(String plain) {
		if (plain == null) {
			return null;
		}
		try {
			byte[] iv = new byte[IV_BYTES];
			random.nextBytes(iv);
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
			byte[] sealed = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
			return PREFIX + Base64.getEncoder().encodeToString(
					ByteBuffer.allocate(iv.length + sealed.length).put(iv).put(sealed).array());
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException("Encryption failed", e);
		}
	}

	public String decrypt(String stored) {
		if (stored == null) {
			return null;
		}
		if (!stored.startsWith(PREFIX)) {
			throw new IllegalArgumentException("Not an encrypted value");
		}
		try {
			byte[] all = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
			Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
			cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, all, 0, IV_BYTES));
			return new String(cipher.doFinal(all, IV_BYTES, all.length - IV_BYTES), StandardCharsets.UTF_8);
		}
		catch (GeneralSecurityException e) {
			throw new IllegalStateException("Decryption failed: wrong key or tampered value", e);
		}
	}
}
