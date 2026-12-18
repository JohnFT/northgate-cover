package com.northgate.simple.identity.common.repository;

import com.northgate.simple.identity.common.entity.UserCredentials;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface UserCredentialsRepository extends JpaRepository<UserCredentials, UUID> {
}
