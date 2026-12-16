package com.northgate.insurance.identity.internal.adapter.out.persistence.repositories;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.northgate.insurance.user.internal.adapter.out.persistence.entities.UserEntity;

public interface UserJpaRepository extends JpaRepository<UserEntity, UUID> {

    Optional<UserEntity> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByIdNumber(String idNumber);

}
