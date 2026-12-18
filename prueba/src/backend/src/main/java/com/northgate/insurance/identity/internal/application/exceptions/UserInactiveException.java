package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class UserInactiveException
        extends BusinessException {

    public UserInactiveException() {

        super(
                ErrorCode.USER_INACTIVE,
                "User is inactive");
    }
}