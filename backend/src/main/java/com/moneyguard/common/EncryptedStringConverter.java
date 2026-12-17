package com.moneyguard.common;

import org.springframework.stereotype.Component;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * JPA converter that stores a String column encrypted. Use it on a field with
 * {@code @Convert(converter = EncryptedStringConverter.class)}. It is a Spring bean, so
 * Hibernate gets it with the key already injected.
 */
@Component
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {

	private final FieldEncryptor encryptor;

	public EncryptedStringConverter(FieldEncryptor encryptor) {
		this.encryptor = encryptor;
	}

	@Override
	public String convertToDatabaseColumn(String attribute) {
		return encryptor.encrypt(attribute);
	}

	@Override
	public String convertToEntityAttribute(String dbData) {
		return encryptor.decrypt(dbData);
	}
}
