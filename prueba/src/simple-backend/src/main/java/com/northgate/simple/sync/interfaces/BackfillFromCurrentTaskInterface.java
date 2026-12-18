package com.northgate.simple.sync.interfaces;

/**
 * Copies the quotes and policies that the main backend had before the sync
 * started, by replaying its outbox through the normal import. Safe to repeat.
 */
public interface BackfillFromCurrentTaskInterface {

    /** @return how many events changed this schema */
    int execute();
}
