package com.northgate.simple.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.northgate.simple.bean.entity.ProcessedEvent;

/** Events of the main backend already applied (consumer idempotency). */
public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {
}
