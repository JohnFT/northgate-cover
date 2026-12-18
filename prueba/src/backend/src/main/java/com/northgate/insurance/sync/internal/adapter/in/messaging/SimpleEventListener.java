package com.northgate.insurance.sync.internal.adapter.in.messaging;

import java.util.Objects;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageListener;

import com.northgate.insurance.sync.internal.application.SimpleEventImporter;

/** One message = one imported event. A failure rejects it to the dead letter queue. */
public class SimpleEventListener implements MessageListener {

    private final SimpleEventImporter importer;

    public SimpleEventListener(SimpleEventImporter importer) {
        this.importer = Objects.requireNonNull(importer);
    }

    @Override
    public void onMessage(Message message) {
        importer.importEvent(message.getBody());
    }
}
