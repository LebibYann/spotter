package io.github.lebibyann.spotter.journal;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** An athlete's one-rep max per exercise, from a test or an estimate (R4). */
public interface Maxes {

	/** The max in kg that loads are computed from (R3), or empty when the athlete has none. */
	Optional<BigDecimal> current(UUID athleteId, UUID exerciseId);

	/** Records an estimated max from a logged set when R4 says it replaces the current one. */
	void considerSet(UUID athleteId, UUID exerciseId, BigDecimal kg, int reps, LocalDate on);

}
