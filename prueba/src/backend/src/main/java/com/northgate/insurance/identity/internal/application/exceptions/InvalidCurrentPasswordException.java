package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class InvalidCurrentPasswordException
        extends BusinessException {

    public InvalidCurrentPasswordException() {

        super(
                ErrorCode.INVALID_PASSWORD,
                "Current password is incorrect");
    }
}