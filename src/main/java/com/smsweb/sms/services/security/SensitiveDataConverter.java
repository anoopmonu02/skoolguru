package com.smsweb.sms.services.security;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.springframework.stereotype.Component;

/**
 * Put {@code @Convert(converter = SensitiveDataConverter.class)} on an entity field and it is
 * encrypted on every save and decrypted on every read, whichever flow touches it.
 * Spring Boot lets Hibernate build this as a Spring bean, so the cipher is injected.
 *
 * Do NOT add it to a field the code searches by value in a query (e.g. findByEmail,
 * PEN look-ups): an encrypted value never matches. Such fields need a search-hash column.
 */
@Component
@Converter
public class SensitiveDataConverter implements AttributeConverter<String, String> {

    private final SensitiveDataCipher cipher;

    public SensitiveDataConverter(SensitiveDataCipher cipher) {
        this.cipher = cipher;
    }

    @Override
    public String convertToDatabaseColumn(String plain) {
        return cipher.encrypt(plain);
    }

    @Override
    public String convertToEntityAttribute(String stored) {
        return cipher.decrypt(stored);
    }
}
