package com.northgate.insurance.projection.internal.application.ports;

/**
 * Rebuild support. Truncates every read model table, inbox, checkpoint and
 * staging table in one statement, so a replay of the event history starts
 * from an empty, consistent state.
 */
public interface ReadModelMaintenanceInterface {

    void truncateAll();
}
