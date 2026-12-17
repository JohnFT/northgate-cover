package com.northgate.insurance.platform.internal.application.ports;

import com.northgate.insurance.shared.messaging.IntegrationEvent;

public interface IntegrationEventSerializerInterface {

    byte[] serialize(IntegrationEvent event);
}