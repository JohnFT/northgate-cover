package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class UserNotFoundException
        extends BusinessException {

    public UserNotFoundException() {

        super(
                ErrorCode.USER_NOT_FOUND,
                "User not found");
    }
}