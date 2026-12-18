package com.northgate.insurance.shared.audit;

import java.util.List;

public interface AuditRepositoryInterface {

    void append(AuditEvent event);

    void appendAll(List<AuditEvent> events);

}
