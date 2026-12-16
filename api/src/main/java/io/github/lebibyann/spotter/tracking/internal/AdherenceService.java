package io.github.lebibyann.spotter.tracking.internal;

import io.github.lebibyann.spotter.identity.Roster;
import io.github.lebibyann.spotter.programs.Schedule;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.CycleAdherence;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.Session;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * An athlete's adherence for their coach (R5). A coach reaches an athlete only while the athlete is
 * subscribed to them, and sees only the plans they assigned (R1).
 */
@Service
@Transactional(readOnly = true)
class AdherenceService {

	private final Roster roster;
	private final Schedule schedule;
	private final TrackedSessionRepository tracked;
	private final Clock clock;

	AdherenceService(Roster roster, Schedule schedule, TrackedSessionRepository tracked, Clock clock) {
		this.roster = roster;
		this.schedule = schedule;
		this.tracked = tracked;
		this.clock = clock;
	}

	/**
	 * Per cycle and per week. Until coaches define cycles, one cycle is one assignment, and its weeks
	 * are the program's weeks counted from the assignment's start, as the plan dates its sessions.
	 */
	List<CycleAdherence> of(CurrentUser caller, UUID athleteId) {
		// Anyone but the athlete's coach gets the same 404 as a missing athlete (R1).
		if (caller.role() != Role.COACH || !roster.coaches(caller.id(), athleteId)) {
			throw new ResourceNotFound();
		}
		var logs = tracked.findByAthleteId(athleteId)
			.stream()
			.collect(Collectors.toMap(TrackedSession::plannedSessionId, Function.identity()));
		var sessions = schedule.assignedBy(caller.id(), athleteId)
			.stream()
			.map(planned -> new Session(planned.assignmentId(), planned.week(), planned.on(),
					Optional.ofNullable(logs.get(planned.id())).map(TrackedSession::log)))
			.toList();
		return AdherenceRule.perCycle(sessions, LocalDate.now(clock));
	}

}
