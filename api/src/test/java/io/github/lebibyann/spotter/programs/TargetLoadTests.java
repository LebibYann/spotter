package io.github.lebibyann.spotter.programs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.lebibyann.spotter.programs.TargetLoad.CannotCompute;
import io.github.lebibyann.spotter.programs.TargetLoad.Kilograms;
import io.github.lebibyann.spotter.programs.TargetLoad.Rpe;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** R3: a load in % of max is computed from the athlete's current max, rounded to the increment. */
class TargetLoadTests {

	private static final LoadIncrement DEFAULT = LoadIncrement.DEFAULT;

	@Test
	void theDefaultIncrementIsTwoAndAHalfKilograms() {
		assertThat(DEFAULT.kg()).isEqualByComparingTo("2.5");
	}

	@Test
	void aPercentOfMaxIsThePercentTimesTheMax() {
		assertThat(kg(percent("75", "140"))).isEqualByComparingTo("105");
	}

	@Test
	void theLoadIsRoundedToTheNearestIncrement() {
		// 80 % of 142.5 is 114: 115 is nearer than 112.5.
		assertThat(kg(percent("80", "142.5"))).isEqualByComparingTo("115");
		// 70 % of 140.5 is 98.35: 97.5 is nearer than 100.
		assertThat(kg(percent("70", "140.5"))).isEqualByComparingTo("97.5");
	}

	@Test
	void aLoadHalfwayBetweenTwoIncrementsRoundsUp() {
		// 61 % of 125 is 76.25, halfway between 75 and 77.5.
		assertThat(kg(percent("61", "125"))).isEqualByComparingTo("77.5");
	}

	@Test
	void theCoachsIncrementReplacesTheDefault() {
		var max = Optional.of(new BigDecimal("142.5"));

		assertThat(kg(TargetLoad.of(LoadType.PERCENT_OF_MAX, new BigDecimal("80"), max, new LoadIncrement(new BigDecimal("5")))))
			.isEqualByComparingTo("115");
		assertThat(kg(TargetLoad.of(LoadType.PERCENT_OF_MAX, new BigDecimal("80"), max, new LoadIncrement(BigDecimal.ONE))))
			.isEqualByComparingTo("114");
	}

	@Test
	void withoutAMaxTheLoadCannotBeComputed() {
		var load = TargetLoad.of(LoadType.PERCENT_OF_MAX, new BigDecimal("75"), Optional.empty(), DEFAULT);

		assertThat(load).isInstanceOf(CannotCompute.class);
	}

	@Test
	void aLoadInKilogramsIsKeptAsWrittenAndNeedsNoMax() {
		var load = TargetLoad.of(LoadType.KG, new BigDecimal("101"), Optional.empty(), DEFAULT);

		assertThat(kg(load)).isEqualByComparingTo("101");
	}

	@Test
	void aLoadInRpeStaysAnRpe() {
		var load = TargetLoad.of(LoadType.RPE, new BigDecimal("8.5"), Optional.of(new BigDecimal("140")), DEFAULT);

		assertThat(load).isInstanceOfSatisfying(Rpe.class, rpe -> assertThat(rpe.rpe()).isEqualByComparingTo("8.5"));
	}

	@Test
	void anIncrementIsPositive() {
		assertThatThrownBy(() -> new LoadIncrement(BigDecimal.ZERO)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> new LoadIncrement(new BigDecimal("-2.5"))).isInstanceOf(IllegalArgumentException.class);
	}

	private static TargetLoad percent(String percent, String max) {
		return TargetLoad.of(LoadType.PERCENT_OF_MAX, new BigDecimal(percent), Optional.of(new BigDecimal(max)), DEFAULT);
	}

	private static BigDecimal kg(TargetLoad load) {
		assertThat(load).isInstanceOf(Kilograms.class);
		return ((Kilograms) load).kg();
	}

}
