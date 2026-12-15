package io.github.lebibyann.spotter.programs;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * What the journal tells an athlete's plan when the athlete logs a session. A logged session keeps what
 * was planned: new versions no longer move it (R2). {@code programs} never listens to the journal, so the
 * journal calls this in the transaction that records the log.
 */
public interface PlanLogging {

	/**
	 * Marks the athlete's planned session logged, unless it already is, and returns it as planned at that
	 * moment. A publication of the program in progress finishes first. Empty when the athlete has no such
	 * session (R1).
	 */
	Optional<PlannedSessionView> markLogged(UUID athleteId, UUID plannedSessionId, Instant loggedAt);

}
