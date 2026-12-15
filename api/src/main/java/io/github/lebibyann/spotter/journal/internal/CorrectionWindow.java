package io.github.lebibyann.spotter.journal.internal;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** R6: how long after logging an athlete can correct a session. 72 h by default; the coach can change it (D9). */
record CorrectionWindow(Duration length) {

	static final CorrectionWindow DEFAULT = new CorrectionWindow(Duration.ofHours(72));

	CorrectionWindow {
		if (length == null || length.isNegative() || length.isZero()) {
			throw new IllegalArgumentException("A correction window is a positive duration, not " + length + ".");
		}
	}

	/** Whether a session logged at {@code loggedAt} can still be corrected. At exactly the end, it is locked. */
	boolean allows(Instant loggedAt, Clock clock) {
		return clock.instant().isBefore(closesAt(loggedAt));
	}

	Instant closesAt(Instant loggedAt) {
		return loggedAt.plus(length);
	}

}
