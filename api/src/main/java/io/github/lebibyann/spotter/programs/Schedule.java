package io.github.lebibyann.spotter.programs;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** An athlete's planned sessions, for other modules, such as the journal for the athlete's day. */
public interface Schedule {

	/** The athlete's planned sessions from {@code from} to {@code to}, both included, by date. */
	List<PlannedSessionView> plannedFor(UUID athleteId, LocalDate from, LocalDate to);

}
