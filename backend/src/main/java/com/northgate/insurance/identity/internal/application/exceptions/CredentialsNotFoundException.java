package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class CredentialsNotFoundException
        extends BusinessException {

    public CredentialsNotFoundException() {

        super(
                ErrorCode.CREDENTIALS_NOT_FOUND,
                "User credentials not found");
    }
}