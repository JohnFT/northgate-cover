package com.northgate.insurance.shared.events;

import java.util.List;

import com.northgate.insurance.shared.audit.AuditEventMapperInterface;
import com.northgate.insurance.shared.interfaces.DomainEventInterface;
import com.northgate.insurance.shared.messaging.IntegrationEventMapperInterface;

public interface EventProcessorInterface {

    void process(
            List<DomainEventInterface> events,
            EventProcessingContext context,
            AuditEventMapperInterface auditMapper,
            IntegrationEventMapperInterface integrationMapper);
}