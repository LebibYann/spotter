package io.github.lebibyann.spotter.journal;

import java.time.Instant;
import java.util.UUID;

/**
 * An athlete corrected a logged session within the correction window (R6), for {@code tracking}: the
 * number of sets logged may have changed, and adherence counts what is logged (R5, D37). After the
 * window closes, a log no longer changes, so no event follows.
 */
public record SessionCorrected(UUID athleteId, UUID plannedSessionId, int setsLogged, int setsPlanned,
		Instant correctedAt) {
}
