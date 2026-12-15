package io.github.lebibyann.spotter.programs;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * The load an athlete aims for on a planned exercise (D8, R3). A pure function: the caller looks up
 * the athlete's current max, because {@code programs} never calls {@code journal}.
 */
public sealed interface TargetLoad {

	/** A load in kg, as the coach wrote it or as computed from a % of max. */
	record Kilograms(BigDecimal kg) implements TargetLoad {
	}

	/** A load the athlete picks to reach this RPE. */
	record Rpe(BigDecimal rpe) implements TargetLoad {
	}

	/** A % of max for an athlete with no max on that exercise: no load is invented (R3). */
	record CannotCompute() implements TargetLoad {
	}

	/**
	 * @param value the planned load value, in the unit {@code type} names
	 * @param currentMax the athlete's current max in kg on the exercise, if any
	 */
	static TargetLoad of(LoadType type, BigDecimal value, Optional<BigDecimal> currentMax, LoadIncrement increment) {
		return switch (type) {
			case KG -> new Kilograms(value);
			case RPE -> new Rpe(value);
			case PERCENT_OF_MAX -> currentMax
				.<TargetLoad>map(max -> new Kilograms(increment.round(max.multiply(value).movePointLeft(2))))
				.orElseGet(CannotCompute::new);
		};
	}

}
