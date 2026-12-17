package com.northgate.insurance.platform.internal.adapters.in.web.resolvers;

import java.util.UUID;

import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.northgate.insurance.platform.api.interfaces.EventProcessingContextResolverInterface;
import com.northgate.insurance.platform.internal.adapters.in.web.filters.CorrelationIdFilter;
import com.northgate.insurance.shared.events.EventProcessingContext;

public class EventProcessingContextResolver
        implements EventProcessingContextResolverInterface {

    @Override
    public EventProcessingContext resolve() {

        var attributes = RequestContextHolder
                .getRequestAttributes();

        if (!(attributes instanceof ServletRequestAttributes servletAttributes)) {

            throw new IllegalStateException(
                    "No HTTP request context is available");
        }

        var request = servletAttributes.getRequest();

        var correlationId = request.getAttribute(
                CorrelationIdFilter.ATTRIBUTE_NAME);

        if (!(correlationId instanceof String value)) {

            throw new IllegalStateException(
                    "Request correlation ID is missing");
        }

        // An HTTP request is the root cause of the events it produces, so
        // its correlation id is also their causation id (same convention as
        // the administrator bootstrap).
        var requestId = UUID.fromString(value);

        return new EventProcessingContext(
                requestId,
                requestId);
    }
}