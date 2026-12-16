package com.northgate.insurance.identity.internal.application.ports;

import com.northgate.insurance.identity.internal.domain.valueobjects.PasswordHash;

public interface PasswordEncoderInterface {

    PasswordHash encode(String rawPassword);

    boolean matches(
            String rawPassword,
            PasswordHash passwordHash);

    boolean needsUpgrade(PasswordHash passwordHash);

}
