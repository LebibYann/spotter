package io.github.lebibyann.spotter.identity;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** The "takes subscriptions now" rule of the directory (D29, D30), without Spring. */
class CoachSettingsViewTests {

	@Test
	void aCoachWithSubscriptionsOffTakesNoneWhateverTheirLoad() {
		assertThat(new CoachSettingsView(null, false, false, false).takesSubscriptions(0)).isFalse();
	}

	@Test
	void aCoachWithNoLimitAlwaysTakesSubscriptions() {
		assertThat(new CoachSettingsView(null, false, true, false).takesSubscriptions(500)).isTrue();
	}

	@Test
	void aCoachTakesSubscriptionsOnlyWhileUnderTheirMaximum() {
		var settings = new CoachSettingsView(3, false, true, false);

		assertThat(settings.takesSubscriptions(2)).isTrue();
		assertThat(settings.takesSubscriptions(3)).isFalse();
		assertThat(settings.takesSubscriptions(4)).isFalse();
	}

}
