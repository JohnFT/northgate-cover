package com.northgate.insurance.quotation.internal.domain.valueobject;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

/**
 * Company identification of a quote: its kind and number. Only the length of
 * the number is checked (1 to {@value #MAX_LENGTH} characters, trimmed); the
 * format is not, whatever the kind.
 */
public record BusinessIdentification(Type type, String number) {
    public enum Type { NIT, VAT, EIN, OTHER }

    public static final int MAX_LENGTH = 20;

    public BusinessIdentification {
        if (type == null || number == null) throw invalid();
        number = number.strip();
        if (number.isEmpty() || number.length() > MAX_LENGTH) throw invalid();
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.INVALID_BUSINESS_ID, "Invalid company identification");
    }
}
