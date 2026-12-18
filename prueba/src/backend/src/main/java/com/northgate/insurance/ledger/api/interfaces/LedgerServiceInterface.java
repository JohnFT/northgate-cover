package com.northgate.insurance.ledger.api.interfaces;

import java.util.Currency;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.ledger.api.models.MovementInformation;
import com.northgate.insurance.ledger.api.models.RegisterMovementRequest;
import com.northgate.insurance.shared.Money;

public interface LedgerServiceInterface {

    MovementInformation register(
            RegisterMovementRequest request);

    List<MovementInformation> registerAll(
            List<RegisterMovementRequest> requests);

    Optional<MovementInformation> findById(
            UUID movementId);

    List<MovementInformation> findByPolicyId(
            UUID policyId);

    Money getNetPremium(
            UUID policyId,
            Currency currency);
}