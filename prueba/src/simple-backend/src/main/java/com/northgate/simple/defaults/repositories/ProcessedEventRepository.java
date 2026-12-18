package com.northgate.simple.defaults.repositories;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.northgate.simple.defaults.models.entity.ProcessedEvent;

/** Events of the main backend already applied (consumer idempotency). */
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {
}
