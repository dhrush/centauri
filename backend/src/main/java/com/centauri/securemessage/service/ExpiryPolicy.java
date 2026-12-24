package com.centauri.securemessage.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** The one definition of "too old", shared by the scheduled job and message retrieval. */
@Component
public class ExpiryPolicy {
    private final Clock clock;
    private final Duration after;

    public ExpiryPolicy(Clock clock, @Value("${app.expiry.after}") Duration after) {
        if (after.isNegative() || after.isZero()) {
            throw new IllegalStateException("app.expiry.after must be positive");
        }
        this.clock = clock;
        this.after = after;
    }

    /** Messages sent strictly before this instant are overdue. */
    public Instant cutoff() {
        return clock.instant().minus(after);
    }
}
