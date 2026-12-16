package com.northgate.insurance.identity.internal.adapter.out.persistence.repositories;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.northgate.insurance.identity.internal.adapter.out.persistence.entities.UserCredentialsEntity;

public interface UserCredentialsJpaRepository
        extends JpaRepository<UserCredentialsEntity, UUID> {

}