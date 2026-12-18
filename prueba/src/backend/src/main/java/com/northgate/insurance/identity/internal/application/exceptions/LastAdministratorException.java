package com.northgate.insurance.identity.internal.application.exceptions;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class LastAdministratorException
        extends BusinessException {

    public LastAdministratorException() {

        super(
                ErrorCode.LAST_ADMINISTRATOR_PROTECTED,
                "The last active administrator cannot be removed");
    }
}