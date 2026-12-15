package io.github.lebibyann.spotter.identity;

import java.time.Instant;
import java.util.UUID;

/**
 * An active subscription ended, because either side ended it or the athlete started another one. The
 * coach loses access to the athlete's data (D30, R1).
 */
public record SubscriptionEnded(UUID subscriptionId, UUID coachId, UUID athleteId, Instant endedAt) {
}
