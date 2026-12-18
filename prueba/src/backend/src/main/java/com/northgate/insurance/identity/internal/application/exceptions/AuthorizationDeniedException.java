package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class AuthorizationDeniedException
        extends BusinessException {

    public AuthorizationDeniedException() {

        super(
                ErrorCode.ACCESS_DENIED,
                "Access denied");
    }
}