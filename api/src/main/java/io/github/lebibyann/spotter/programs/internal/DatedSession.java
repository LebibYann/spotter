package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.programs.internal.Plan.PlannedSession;
import java.time.LocalDate;

/** Session {@code session} of week {@code week} of a version, both from 1, placed on a date. */
record DatedSession(int week, int session, LocalDate on, PlannedSession content) {

	Position position() {
		return new Position(week, session);
	}

	/** Where a session sits in a version, whatever its date. */
	record Position(int week, int session) {
	}

}
