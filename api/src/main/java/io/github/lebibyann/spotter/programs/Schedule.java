package io.github.lebibyann.spotter.programs;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** An athlete's planned sessions, for other modules, such as the journal for the athlete's day. */
public interface Schedule {

	/** The athlete's planned sessions from {@code from} to {@code to}, both included, by date. */
	List<PlannedSessionView> plannedFor(UUID athleteId, LocalDate from, LocalDate to);

	/**
	 * The sessions of every plan this coach assigned to the athlete, by date. Plans from another coach
	 * stay theirs (R1). Checking that the coach coaches the athlete now is the caller's job.
	 */
	List<PlannedSessionView> assignedBy(UUID coachId, UUID athleteId);

}
