package io.github.lebibyann.spotter.journal.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** R4, without Spring. */
class EstimatedMaxTests {

	private static final Optional<BigDecimal> NO_MAX = Optional.empty();

	@Test
	void epleyEstimatesTheOneRepMaxFromASet() {
		assertThat(EstimatedMax.of(new BigDecimal("100"), 5)).contains(new BigDecimal("116.67"));
	}

	@Test
	void aSingleRepEstimatesAboveItsLoad() {
		assertThat(EstimatedMax.of(new BigDecimal("150"), 1)).contains(new BigDecimal("155.00"));
	}

	@Test
	void tenRepsStillGiveAnEstimate() {
		assertThat(EstimatedMax.of(new BigDecimal("60"), 10)).contains(new BigDecimal("80.00"));
	}

	@Test
	void elevenRepsGiveNoEstimate() {
		assertThat(EstimatedMax.of(new BigDecimal("60"), 11)).isEmpty();
	}

	@Test
	void aSetWithoutRepsGivesNoEstimate() {
		assertThat(EstimatedMax.of(new BigDecimal("60"), 0)).isEmpty();
	}

	@Test
	void aSetWithoutLoadGivesNoEstimate() {
		assertThat(EstimatedMax.of(BigDecimal.ZERO, 8)).isEmpty();
		assertThat(EstimatedMax.replacing(NO_MAX, BigDecimal.ZERO, 8)).isEmpty();
	}

	@Test
	void anEstimateBecomesTheMaxWhenThereIsNone() {
		assertThat(EstimatedMax.replacing(NO_MAX, new BigDecimal("100"), 5)).contains(new BigDecimal("116.67"));
	}

	@Test
	void anEstimateAboveTheMaxReplacesIt() {
		assertThat(EstimatedMax.replacing(Optional.of(new BigDecimal("110")), new BigDecimal("100"), 5))
			.contains(new BigDecimal("116.67"));
	}

	@Test
	void anEstimateEqualToTheMaxDoesNotReplaceIt() {
		assertThat(EstimatedMax.replacing(Optional.of(new BigDecimal("80")), new BigDecimal("60"), 10)).isEmpty();
	}

	@Test
	void anEstimateBelowTheMaxDoesNotReplaceIt() {
		assertThat(EstimatedMax.replacing(Optional.of(new BigDecimal("120")), new BigDecimal("100"), 5)).isEmpty();
	}

	@Test
	void elevenRepsNeverReplaceTheMax() {
		assertThat(EstimatedMax.replacing(NO_MAX, new BigDecimal("100"), 11)).isEmpty();
	}

}
