package com.northgate.insurance.platform.internal.application.services.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.northgate.insurance.platform.internal.application.models.messaging.PublicationResult;
import com.northgate.insurance.platform.internal.application.models.messaging.PublicationStatus;

class PublicationResultTest {

    @Test
    void classifiesOutcomes() {
        assertThat(PublicationResult.confirmed().isConfirmed()).isTrue();
        assertThat(PublicationStatus.UNROUTABLE.isRetryable()).isTrue();
        assertThat(PublicationStatus.UNROUTABLE.isPossiblyDelivered()).isFalse();
        assertThat(PublicationStatus.TIMEOUT.isPossiblyDelivered()).isTrue();
        assertThat(PublicationStatus.SERIALIZATION_ERROR.isRetryable()).isFalse();
        assertThat(PublicationStatus.INTERRUPTED.isRetryable()).isFalse();
    }

    @Test
    void detailIsSingleLineAndBounded() {
        var result = PublicationResult.failure(PublicationStatus.TRANSPORT_ERROR, "line1\nline2\r\t" + "x".repeat(900));
        assertThat(result.detail()).doesNotContain("\n", "\r", "\t");
        assertThat(result.detail()).hasSizeLessThanOrEqualTo(PublicationResult.MAX_DETAIL_LENGTH);
        assertThat(result.errorDescription()).startsWith("TRANSPORT_ERROR");
    }
}
