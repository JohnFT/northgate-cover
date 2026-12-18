package com.northgate.simple.sync.repository;

import com.northgate.simple.sync.entity.ProcessedEvent;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

/** Events of the main backend already applied (consumer idempotency). */
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {
}
