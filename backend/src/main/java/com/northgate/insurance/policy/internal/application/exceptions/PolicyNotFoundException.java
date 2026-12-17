package com.northgate.insurance.policy.internal.application.exceptions;

import java.util.UUID;

import com.northgate.insurance.shared.exceptions.BusinessException;
import com.northgate.insurance.shared.exceptions.ErrorCode;

public class PolicyNotFoundException extends BusinessException {

    public PolicyNotFoundException(UUID policyId) {

        super(
                ErrorCode.POLICY_NOT_FOUND,
                "Policy not found: " + policyId);
    }
}