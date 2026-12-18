package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class CredentialsNotLockedException
        extends BusinessException {

    public CredentialsNotLockedException() {

        super(
                ErrorCode.CREDENTIALS_NOT_LOCKED,
                "User credentials are not locked");
    }
}