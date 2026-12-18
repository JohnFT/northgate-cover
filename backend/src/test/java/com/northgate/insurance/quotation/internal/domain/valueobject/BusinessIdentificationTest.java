package com.northgate.insurance.quotation.internal.domain.valueobject;

import static org.junit.jupiter.api.Assertions.*;
import static com.northgate.insurance.quotation.internal.domain.valueobject.BusinessIdentification.Type.*;

import org.junit.jupiter.api.Test;
import com.northgate.insurance.shared.exceptions.BusinessException;

class BusinessIdentificationTest {
    @Test
    void keepsTheNumberAsTypedWhateverTheFormat() {
        assertEquals("900123456-7", new BusinessIdentification(NIT, " 900123456-7 ").number());
        assertEquals("123", new BusinessIdentification(EIN, "123").number());
        assertEquals("de ab/12", new BusinessIdentification(VAT, "de ab/12").number());
        assertEquals("x".repeat(20), new BusinessIdentification(OTHER, "x".repeat(20)).number());
    }

    @Test
    void checksOnlyTheLength() {
        assertThrows(BusinessException.class, () -> new BusinessIdentification(NIT, "x".repeat(21)));
        assertThrows(BusinessException.class, () -> new BusinessIdentification(NIT, "   "));
        assertThrows(BusinessException.class, () -> new BusinessIdentification(NIT, null));
        assertThrows(BusinessException.class, () -> new BusinessIdentification(null, "1"));
    }
}
