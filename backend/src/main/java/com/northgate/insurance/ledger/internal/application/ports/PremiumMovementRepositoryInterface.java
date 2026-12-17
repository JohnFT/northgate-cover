package com.northgate.insurance.ledger.internal.application.ports;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.northgate.insurance.ledger.internal.domain.entities.PremiumMovement;
import com.northgate.insurance.ledger.internal.domain.valueobjects.MovementId;

public interface PremiumMovementRepositoryInterface {

    Optional<PremiumMovement> findById(MovementId id);

    List<PremiumMovement> findByPolicyId(UUID policyId);

    boolean existsById(MovementId id);

    void append(PremiumMovement movement);

    void appendAll(List<PremiumMovement> movements);
}