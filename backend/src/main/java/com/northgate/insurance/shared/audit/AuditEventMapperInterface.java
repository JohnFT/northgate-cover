package com.northgate.insurance.shared.audit;

import com.northgate.insurance.shared.interfaces.DomainEventInterface;

public interface AuditEventMapperInterface {
    AuditEvent map(DomainEventInterface event);
}
