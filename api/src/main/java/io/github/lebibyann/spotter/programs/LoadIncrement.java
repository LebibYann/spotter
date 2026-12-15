package io.github.lebibyann.spotter.programs;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** The step loads are rounded to (R3). 2.5 kg by default; the coach can change it (D9). */
public record LoadIncrement(BigDecimal kg) {

	public static final LoadIncrement DEFAULT = new LoadIncrement(new BigDecimal("2.5"));

	public LoadIncrement {
		if (kg == null || kg.signum() <= 0) {
			throw new IllegalArgumentException("An increment is a positive number of kg, not " + kg + ".");
		}
	}

	/** The nearest multiple of the increment; a load halfway between two rounds up. */
	BigDecimal round(BigDecimal load) {
		return load.divide(kg, 0, RoundingMode.HALF_UP).multiply(kg);
	}

}
