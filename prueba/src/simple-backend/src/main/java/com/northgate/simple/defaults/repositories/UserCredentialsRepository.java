package com.northgate.simple.defaults.repositories;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.northgate.simple.defaults.models.entity.UserCredentials;

public interface UserCredentialsRepository extends JpaRepository<UserCredentials, UUID> {
}
