package io.github.lebibyann.spotter.journal.internal;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/** R4: the Epley estimate of a one-rep max, and whether it replaces the current max. */
final class EstimatedMax {

	// Epley is unreliable past 10 reps, so a longer set says nothing about the max.
	static final int MAX_REPS = 10;
	private static final BigDecimal THIRTY = BigDecimal.valueOf(30);

	private EstimatedMax() {
	}

	/**
	 * 1RM = load × (1 + reps / 30), to the hundredth of a kg, for 1 to 10 reps. A set with no load, such as
	 * a bodyweight set, says nothing about the max.
	 */
	static Optional<BigDecimal> of(BigDecimal kg, int reps) {
		if (kg.signum() <= 0 || reps < 1 || reps > MAX_REPS) {
			return Optional.empty();
		}
		// load × (30 + reps) / 30 divides once, so the rounding happens once.
		return Optional.of(kg.multiply(BigDecimal.valueOf(30L + reps)).divide(THIRTY, 2, RoundingMode.HALF_UP));
	}

	/** The estimate to record, only when it exceeds the current max. An equal one changes nothing. */
	static Optional<BigDecimal> replacing(Optional<BigDecimal> currentMax, BigDecimal kg, int reps) {
		return of(kg, reps).filter(estimate -> currentMax.map(max -> estimate.compareTo(max) > 0).orElse(true));
	}

}
