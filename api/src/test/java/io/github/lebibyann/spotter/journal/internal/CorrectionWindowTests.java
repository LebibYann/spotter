package io.github.lebibyann.spotter.journal.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** R6, without Spring. */
class CorrectionWindowTests {

	private static final Instant LOGGED_AT = Instant.parse("2026-12-14T18:30:00Z");

	@Test
	void aSessionCanBeCorrectedRightAfterItIsLogged() {
		assertThat(CorrectionWindow.DEFAULT.allows(LOGGED_AT, at(LOGGED_AT))).isTrue();
	}

	@Test
	void aSessionCanBeCorrectedUntilJustBefore72Hours() {
		assertThat(CorrectionWindow.DEFAULT.allows(LOGGED_AT, at(LOGGED_AT.plus(Duration.ofHours(72)).minusNanos(1))))
			.isTrue();
	}

	@Test
	void atExactly72HoursTheSessionIsLocked() {
		assertThat(CorrectionWindow.DEFAULT.allows(LOGGED_AT, at(LOGGED_AT.plus(Duration.ofHours(72))))).isFalse();
	}

	@Test
	void after72HoursTheSessionStaysLocked() {
		assertThat(CorrectionWindow.DEFAULT.allows(LOGGED_AT, at(LOGGED_AT.plus(Duration.ofDays(30))))).isFalse();
	}

	@Test
	void theWindowIsADefaultThatCanBeChanged() {
		var day = new CorrectionWindow(Duration.ofHours(24));

		assertThat(day.allows(LOGGED_AT, at(LOGGED_AT.plus(Duration.ofHours(23))))).isTrue();
		assertThat(day.allows(LOGGED_AT, at(LOGGED_AT.plus(Duration.ofHours(24))))).isFalse();
	}

	@Test
	void aWindowHasAPositiveLength() {
		assertThatIllegalArgumentException().isThrownBy(() -> new CorrectionWindow(Duration.ZERO));
		assertThatIllegalArgumentException().isThrownBy(() -> new CorrectionWindow(null));
	}

	private static Clock at(Instant now) {
		return Clock.fixed(now, ZoneOffset.UTC);
	}

}
