package io.github.lebibyann.spotter.journal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * An athlete logged a planned session, for {@code tracking} (D11). Sets logged against sets planned is
 * what adherence counts (R5): a logged set has at least one rep. Published on the first log only; a
 * correction publishes {@link SessionCorrected}.
 *
 * @param version the program version the session followed when it was logged (R2)
 * @param on the date the session was planned for
 */
public record SessionLogged(UUID athleteId, UUID plannedSessionId, UUID programId, int version, int setsLogged,
		int setsPlanned, LocalDate on, Instant loggedAt) {
}
