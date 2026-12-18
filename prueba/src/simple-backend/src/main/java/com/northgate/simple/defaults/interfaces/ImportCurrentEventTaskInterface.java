package com.northgate.simple.defaults.interfaces;

import com.northgate.simple.defaults.beans.event.EventEnvelope;

/**
 * Applies an event of the main backend to the simple schema, with the same ids
 * (origin CURRENT). Each event is applied once; echoes of events this backend
 * produced are skipped.
 */
public interface ImportCurrentEventTaskInterface {

    boolean execute(EventEnvelope event);
}
