package com.northgate.insurance.shared.messaging;

import java.util.List;

public interface OutboxRepositoryInterface {

    void append(IntegrationEvent event);

    void appendAll(List<IntegrationEvent> events);
}
