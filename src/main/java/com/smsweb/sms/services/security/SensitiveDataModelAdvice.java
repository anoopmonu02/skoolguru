package com.smsweb.sms.services.security;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Makes the masker available to every page as the model variable {@code sdm}, e.g.
 * {@code ${sdm.aadhaar(student.aadharNo)}}. Pages must use this instead of {@code @sensitiveDataMasker}
 * or {@code T(...)}: Thymeleaf's restricted mode (used for th:attr, data-* and similar attributes)
 * forbids bean and static-class access and stops the page with
 * "Instantiation of new objects and access to static classes ... is forbidden".
 */
@ControllerAdvice
public class SensitiveDataModelAdvice {

    private final SensitiveDataMasker masker;

    public SensitiveDataModelAdvice(SensitiveDataMasker masker) {
        this.masker = masker;
    }

    @ModelAttribute("sdm")
    public SensitiveDataMasker sdm() {
        return masker;
    }
}
