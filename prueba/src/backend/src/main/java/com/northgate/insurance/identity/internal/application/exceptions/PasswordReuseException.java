package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class PasswordReuseException
        extends BusinessException {

    public PasswordReuseException() {

        super(
                ErrorCode.PASSWORD_REUSE_NOT_ALLOWED,
                "New password must be different from the current password");
    }
}