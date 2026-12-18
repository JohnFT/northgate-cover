package com.northgate.insurance.quotation.internal.domain.valueobject;

import static org.junit.jupiter.api.Assertions.*;
import static com.northgate.insurance.quotation.internal.domain.valueobject.BusinessIdentification.Type.*;

import org.junit.jupiter.api.Test;
import com.northgate.insurance.shared.exceptions.BusinessException;

class BusinessIdentificationTest {
    @Test
    void verifiesAndFormatsDianNumbers() {
        for (String base : java.util.List.of("12345678", "900123456", "1234567890")) {
            int[] weights = {3, 7, 13, 17, 19, 23, 29, 37, 41, 43};
            int sum = 0;
            for (int i = 0; i < base.length(); i++) {
                sum += weights[base.length() - 1 - i] * Character.digit(base.charAt(i), 10);
            }
            int r = sum % 11;
            int digit = r > 1 ? 11 - r : r;
            String normalized = base + "-" + digit;
            assertEquals(normalized, new BusinessIdentification(NIT, base + digit).number());
            assertEquals(normalized, new BusinessIdentification(NIT, normalized).number());
            assertThrows(BusinessException.class, () -> new BusinessIdentification(NIT, base + (digit + 1) % 10));
        }
    }

    @Test
    void validatesOtherFormats() {
        assertEquals("12-3456789", new BusinessIdentification(EIN, "123456789").number());
        assertEquals("DEAB12", new BusinessIdentification(VAT, "deAb12").number());
        assertEquals("Ab-12", new BusinessIdentification(OTHER, "Ab-12").number());
        assertThrows(BusinessException.class, () -> new BusinessIdentification(EIN, "123"));
        assertThrows(BusinessException.class, () -> new BusinessIdentification(VAT, "DE 123"));
        assertThrows(BusinessException.class, () -> new BusinessIdentification(OTHER, "A/3"));
        assertThrows(BusinessException.class, () -> new BusinessIdentification(null, null));
    }
}
