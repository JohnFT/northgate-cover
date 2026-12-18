package com.northgate.simple.sync.listener;

import com.northgate.simple.config.SimpleProperties;
import com.northgate.simple.sync.interfaces.BackfillFromCurrentTaskInterface;

import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Copies the main backend's existing data first, then starts consuming its live
 * events, so a live event never arrives before the history of its aggregate.
 * A failed copy stops the startup (re-running it is safe; SIMPLE_SYNC_BACKFILL=false skips it).
 */
@Component
@ConditionalOnProperty(prefix = "simple.sync", name = "enabled", havingValue = "true")
public class SyncStartup implements ApplicationRunner {

    private final SimpleProperties properties;
    private final BackfillFromCurrentTaskInterface backfill;
    private final RabbitListenerEndpointRegistry listeners;

    public SyncStartup(SimpleProperties properties, BackfillFromCurrentTaskInterface backfill,
            RabbitListenerEndpointRegistry listeners) {
        this.properties = properties;
        this.backfill = backfill;
        this.listeners = listeners;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (properties.sync().backfillOnStartup()) {
            backfill.execute();
        }
        listeners.getListenerContainer(CurrentEventListener.LISTENER_ID).start();
    }
}
