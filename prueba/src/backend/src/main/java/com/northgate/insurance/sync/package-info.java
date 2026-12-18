/**
 * Imports what the simple backend ({@code prueba/src/simple-backend}) publishes:
 * its events, in this backend's envelope and payloads, arrive with routing keys
 * prefixed {@code simple.}. Each one is written to the write model and re-emitted
 * through the outbox with the same event id, so the projections fill the read
 * model as for any local change.
 */
package com.northgate.insurance.sync;
