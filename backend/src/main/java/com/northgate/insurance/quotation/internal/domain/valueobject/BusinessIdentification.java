package com.northgate.insurance.quotation.internal.domain.valueobject;

import java.util.Locale;
import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public record BusinessIdentification(Type type, String number) {
    public enum Type { NIT, VAT, EIN, OTHER }

    private static final int[] WEIGHTS = {3, 7, 13, 17, 19, 23, 29, 37, 41, 43, 47, 53, 59, 67, 71};

    public BusinessIdentification {
        if (type == null || number == null) throw invalid();
        switch (type) {
            case NIT -> {
                if (!number.matches("[0-9]{8,10}-?[0-9]")) throw invalid();
                String digits = number.replace("-", "");
                int last = digits.length() - 1;
                int sum = 0;
                for (int i = 0; i < last; i++) {
                    sum += (digits.charAt(last - i - 1) - '0') * WEIGHTS[i];
                }
                int r = sum % 11;
                if (digits.charAt(last) - '0' != (r > 1 ? 11 - r : r)) throw invalid();
                number = digits.substring(0, last) + "-" + digits.charAt(last);
            }
            case EIN -> {
                if (!number.matches("[0-9]{2}-?[0-9]{7}")) throw invalid();
                number = number.substring(0, 2) + "-" + number.replace("-", "").substring(2);
            }
            case VAT -> {
                if (!number.matches("[A-Za-z]{2}[A-Za-z0-9]{2,13}")) throw invalid();
                number = number.toUpperCase(Locale.ROOT);
            }
            case OTHER -> {
                if (!number.matches("[A-Za-z0-9-]{3,20}")) throw invalid();
            }
        }
    }

    private static BusinessException invalid() {
        return new BusinessException(ErrorCode.INVALID_BUSINESS_ID, "Invalid company identification");
    }
}
