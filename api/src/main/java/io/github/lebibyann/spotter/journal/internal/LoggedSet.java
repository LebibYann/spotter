package io.github.lebibyann.spotter.journal.internal;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * One set as the athlete did it. A load of 0 kg is a set without added load, such as a bodyweight set.
 * RPE runs from 1 to 10, in half points.
 */
record LoggedSet(
	@NotNull UUID exerciseId,
	@NotNull @DecimalMin("0") @Digits(integer = 4, fraction = 2) BigDecimal kg,
	@NotNull @Min(0) @Max(100) Integer reps,
	@NotNull @DecimalMin("1") @DecimalMax("10") @Digits(integer = 2, fraction = 1) BigDecimal rpe) {
}
