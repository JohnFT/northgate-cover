package com.northgate.insurance.policy.internal.application.ports;

import java.time.LocalDate;

import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyNumber;

public interface PolicyNumberGeneratorInterface {

    PolicyNumber generate(LocalDate issuanceDate);
}
