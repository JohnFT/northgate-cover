package com.northgate.insurance.platform.api.interfaces;

import com.northgate.insurance.shared.events.EventProcessingContext;

public interface EventProcessingContextResolverInterface {

    EventProcessingContext resolve();
}