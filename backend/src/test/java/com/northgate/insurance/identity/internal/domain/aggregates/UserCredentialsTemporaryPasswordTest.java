package com.northgate.insurance.identity.internal.domain.aggregates;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.northgate.insurance.identity.api.models.Role;
import com.northgate.insurance.identity.internal.domain.events.TemporaryPasswordActivated;
import com.northgate.insurance.identity.internal.domain.events.TemporaryPasswordIssued;
import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordHash;
import com.northgate.insurance.user.api.models.UserId;

class UserCredentialsTemporaryPasswordTest {

    private static final Instant CREATED = Instant.parse("2026-01-01T00:00:00Z");
    private static final PasswordHash CURRENT = PasswordHash.of("current-hash");
    private static final PasswordHash TEMPORARY = PasswordHash.of("temporary-hash");

    @Test
    void issuingKeepsTheCurrentPassword() {

        var credentials = credentials();
        Instant now = CREATED.plus(Duration.ofDays(1));

        credentials.issueTemporaryPassword(TEMPORARY, now.plus(Duration.ofMinutes(30)), now);

        assertThat(credentials.getPasswordHash()).isEqualTo(CURRENT);
        assertThat(credentials.isPasswordChangeRequired()).isFalse();
        assertThat(credentials.hasValidTemporaryPassword(now)).isTrue();
        assertThat(credentials.pullDomainEvents()).singleElement().isInstanceOf(TemporaryPasswordIssued.class);
    }

    @Test
    void theTemporaryPasswordExpires() {

        var credentials = credentials();
        Instant now = CREATED.plus(Duration.ofDays(1));
        Instant expiresAt = now.plus(Duration.ofMinutes(30));

        credentials.issueTemporaryPassword(TEMPORARY, expiresAt, now);

        assertThat(credentials.hasValidTemporaryPassword(expiresAt.minusMillis(1))).isTrue();
        assertThat(credentials.hasValidTemporaryPassword(expiresAt)).isFalse();
        assertThatThrownBy(() -> credentials.activateTemporaryPassword(expiresAt))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void activatingMakesItThePasswordAndRequiresAChange() {

        var credentials = credentials();
        Instant now = CREATED.plus(Duration.ofDays(1));
        credentials.issueTemporaryPassword(TEMPORARY, now.plus(Duration.ofMinutes(30)), now);
        credentials.pullDomainEvents();

        Instant signIn = now.plus(Duration.ofMinutes(5));
        credentials.activateTemporaryPassword(signIn);

        assertThat(credentials.getPasswordHash()).isEqualTo(TEMPORARY);
        assertThat(credentials.getPasswordChangedAt()).isEqualTo(signIn);
        assertThat(credentials.getTemporaryPasswordHash()).isNull();
        assertThat(credentials.isPasswordChangeRequired()).isTrue();
        assertThat(credentials.pullDomainEvents()).singleElement().isInstanceOf(TemporaryPasswordActivated.class);

        credentials.changePassword(PasswordHash.of("chosen-hash"), credentials.getUserId(), "Changed",
                signIn.plus(Duration.ofMinutes(1)));

        assertThat(credentials.isPasswordChangeRequired()).isFalse();
    }

    @Test
    void changingThePasswordDiscardsAPendingTemporaryPassword() {

        var credentials = credentials();
        Instant now = CREATED.plus(Duration.ofDays(1));
        credentials.issueTemporaryPassword(TEMPORARY, now.plus(Duration.ofMinutes(30)), now);

        credentials.changePassword(PasswordHash.of("chosen-hash"), credentials.getUserId(), "Changed", now);

        assertThat(credentials.hasValidTemporaryPassword(now)).isFalse();
    }

    private static UserCredentials credentials() {
        return UserCredentials.rehydrate(
                UserId.generate(), CURRENT, Set.of(Role.AGENT), 0, null, CREATED,
                null, null, false, CREATED, 1L);
    }
}
