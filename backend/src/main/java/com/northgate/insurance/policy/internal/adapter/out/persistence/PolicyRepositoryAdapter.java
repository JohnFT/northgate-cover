package com.northgate.insurance.policy.internal.adapter.out.persistence;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.CancellationRequestEntity;
import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.PolicyEntity;
import com.northgate.insurance.policy.internal.adapter.out.persistence.entities.PolicyVersionEntity;
import com.northgate.insurance.policy.internal.adapter.out.persistence.mappers.CancellationRequestMapper;
import com.northgate.insurance.policy.internal.adapter.out.persistence.mappers.PolicyMapper;
import com.northgate.insurance.policy.internal.adapter.out.persistence.mappers.PolicyVersionMapper;
import com.northgate.insurance.policy.internal.adapter.out.persistence.repositories.CancellationRequestJpaRepository;
import com.northgate.insurance.policy.internal.adapter.out.persistence.repositories.PolicyJpaRepository;
import com.northgate.insurance.policy.internal.adapter.out.persistence.repositories.PolicyVersionJpaRepository;
import com.northgate.insurance.policy.internal.application.ports.PolicyRepositoryInterface;
import com.northgate.insurance.policy.internal.domain.aggregates.Policy;
import com.northgate.insurance.policy.internal.domain.entities.CancellationRequest;
import com.northgate.insurance.policy.internal.domain.entities.PolicyVersion;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyId;
import com.northgate.insurance.policy.internal.domain.valuobjects.PolicyNumber;
import com.northgate.insurance.shared.exceptions.ConcurrentModificationException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

public class PolicyRepositoryAdapter
        implements PolicyRepositoryInterface {

    private final PolicyJpaRepository policyRepository;

    private final PolicyVersionJpaRepository versionRepository;

    private final CancellationRequestJpaRepository cancellationRepository;

    private final PolicyMapper policyMapper;

    private final PolicyVersionMapper versionMapper;

    private final CancellationRequestMapper cancellationMapper;

    private final EntityManager entityManager;

    public PolicyRepositoryAdapter(
            PolicyJpaRepository policyRepository,
            PolicyVersionJpaRepository versionRepository,
            CancellationRequestJpaRepository cancellationRepository,
            PolicyMapper policyMapper,
            PolicyVersionMapper versionMapper,
            CancellationRequestMapper cancellationMapper,
            EntityManager entityManager) {

        this.policyRepository = policyRepository;
        this.versionRepository = versionRepository;
        this.cancellationRepository = cancellationRepository;
        this.policyMapper = policyMapper;
        this.versionMapper = versionMapper;
        this.cancellationMapper = cancellationMapper;
        this.entityManager = entityManager;
    }

    private Policy rehydrate(PolicyEntity entity) {

        entityManager.lock(
                entity,
                LockModeType.OPTIMISTIC);

        List<PolicyVersionEntity> versions = versionRepository
                .findAllByIdPolicyIdOrderByIdVersionNumberAsc(
                        entity.getId());

        List<CancellationRequestEntity> cancellations = cancellationRepository
                .findAllByPolicyIdOrderByRequestedAtAscIdAsc(
                        entity.getId());

        return policyMapper.toDomain(
                entity,
                versions,
                cancellations);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Policy> findById(PolicyId id) {

        Objects.requireNonNull(id);

        return policyRepository
                .findById(id.value())
                .map(this::rehydrate);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Policy> findByPolicyNumber(
            PolicyNumber policyNumber) {

        Objects.requireNonNull(policyNumber);

        return policyRepository
                .findByPolicyNumber(policyNumber.value())
                .map(this::rehydrate);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Policy> findByQuoteId(UUID quoteId) {

        Objects.requireNonNull(quoteId);

        return policyRepository
                .findByQuoteId(quoteId)
                .map(this::rehydrate);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsById(PolicyId id) {

        return policyRepository.existsById(id.value());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByPolicyNumber(
            PolicyNumber policyNumber) {

        return policyRepository.existsByPolicyNumber(
                policyNumber.value());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existsByQuoteId(UUID quoteId) {

        return policyRepository.existsByQuoteId(quoteId);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void save(Policy policy) {

        Objects.requireNonNull(policy);

        if (policy.isNew()) {

            persistNewPolicy(policy);

            return;
        }

        if (!policy.hasChanges()) {

            return;
        }

        updateExistingPolicy(policy);
    }

    private void persistNewPolicy(Policy policy) {

        PolicyEntity entity = policyMapper.toEntity(policy);

        entityManager.persist(entity);

        entityManager.flush();

        for (PolicyVersion version : policy.getVersions()) {

            entityManager.persist(
                    versionMapper.toEntity(
                            policy.getId(),
                            version));
        }

        for (CancellationRequest cancellation : policy.getCancellations()) {

            entityManager.persist(
                    cancellationMapper.toEntity(
                            policy.getId(),
                            cancellation));
        }

        entityManager.flush();
    }

    private void updateExistingPolicy(Policy policy) {

        PolicyEntity entity = policyRepository
                .findById(policy.getId().value())
                .orElseThrow(() -> new IllegalStateException(
                        "Persisted policy was not found"));

        validateConcurrency(policy, entity);

        policyMapper.updateEntity(policy, entity);

        entityManager.flush();

        persistNewVersions(policy);

        synchronizeCancellations(policy);

        entityManager.flush();
    }

    private void validateConcurrency(
            Policy policy,
            PolicyEntity entity) {

        if (policy.getOriginalVersion() != entity.getVersion()) {

            throw new ConcurrentModificationException(
                    "Policy was modified by another transaction");
        }
    }

    private void persistNewVersions(Policy policy) {

        Map<Long, PolicyVersionEntity> persistedVersions = versionRepository
                .findAllByIdPolicyIdOrderByIdVersionNumberAsc(
                        policy.getId().value())
                .stream()
                .collect(Collectors.toMap(
                        entity -> entity.getId()
                                .getVersionNumber(),
                        Function.identity()));

        for (PolicyVersion version : policy.getVersions()) {

            PolicyVersionEntity existing = persistedVersions.get(
                    version.versionNumber());

            if (existing == null) {

                entityManager.persist(
                        versionMapper.toEntity(
                                policy.getId(),
                                version));

                continue;
            }

            if (!version.equals(versionMapper.toDomain(existing))) {

                throw new IllegalStateException(
                        "Cannot modify an existing policy version");
            }
        }
    }

    private void synchronizeCancellations(Policy policy) {

        Map<UUID, CancellationRequestEntity> persistedCancellations = cancellationRepository
                .findAllByPolicyIdOrderByRequestedAtAscIdAsc(
                        policy.getId().value())
                .stream()
                .collect(Collectors.toMap(
                        CancellationRequestEntity::getId,
                        Function.identity()));

        for (CancellationRequest cancellation : policy.getCancellations()) {

            UUID cancellationId = cancellation.getId().value();

            CancellationRequestEntity existing = persistedCancellations.get(cancellationId);

            if (existing == null) {

                entityManager.persist(
                        cancellationMapper.toEntity(
                                policy.getId(),
                                cancellation));

            } else {

                cancellationMapper.updateEntity(
                        cancellation,
                        existing);
            }
        }
    }
}