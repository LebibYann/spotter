package io.github.lebibyann.spotter.identity;

import java.time.Instant;
import java.util.UUID;

/** A subscription became active: from now on the coach coaches the athlete (D30). */
public record SubscriptionStarted(UUID subscriptionId, UUID coachId, UUID athleteId, Instant startedAt) {
}
