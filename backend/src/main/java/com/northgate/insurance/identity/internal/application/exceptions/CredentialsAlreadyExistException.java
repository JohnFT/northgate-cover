package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class CredentialsAlreadyExistException
        extends BusinessException {

    public CredentialsAlreadyExistException() {

        super(
                ErrorCode.CREDENTIALS_ALREADY_EXIST,
                "User credentials already exist");
    }
}