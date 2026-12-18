package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class CredentialsLockedException
        extends BusinessException {

    public CredentialsLockedException() {

        super(
                ErrorCode.CREDENTIALS_LOCKED,
                "User credentials are locked");
    }
}
