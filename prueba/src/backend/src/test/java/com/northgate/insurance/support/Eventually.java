package com.northgate.insurance.support;

import java.time.Duration;
import java.util.concurrent.Callable;

/** Bounded polling for eventually consistent read models. */
public final class Eventually {

    private Eventually() {
    }

    public static <T> T await(String what, Duration timeout, Callable<T> probe) throws Exception {

        long deadline = System.nanoTime() + timeout.toNanos();
        Throwable last = null;

        while (System.nanoTime() < deadline) {
            try {
                T value = probe.call();
                if (value != null && !Boolean.FALSE.equals(value)) {
                    return value;
                }
            } catch (AssertionError | Exception exception) {
                last = exception;
            }
            Thread.sleep(50);
        }

        throw new AssertionError("Timed out after " + timeout + " waiting for " + what, last);
    }
}
