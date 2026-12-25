package io.github.lebibyann.spotter.tracking.internal;

import io.github.lebibyann.spotter.identity.Roster;
import io.github.lebibyann.spotter.journal.ShortSets;
import io.github.lebibyann.spotter.programs.Schedule;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.CycleAdherence;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.Session;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.Status;
import java.time.Clock;
import java.time.LocalDate;
import io.github.lebibyann.spotter.programs.PlannedSessionView;
import java.util.ArrayList;
import java.util.Comparator;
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
	private final ShortSets shortSets;
	private final Clock clock;

	AdherenceService(Roster roster, Schedule schedule, TrackedSessionRepository tracked, ShortSets shortSets,
			Clock clock) {
		this.roster = roster;
		this.schedule = schedule;
		this.tracked = tracked;
		this.shortSets = shortSets;
		this.clock = clock;
	}

	/**
	 * Per cycle and per week, and each planned session's status in date order. Until coaches define
	 * cycles, one cycle is one assignment, and its weeks are the program's weeks counted from the
	 * assignment's start, as the plan dates its sessions. Both count done with the same rule (R5).
	 */
	AthleteAdherence of(CurrentUser caller, UUID athleteId) {
		// Anyone but the athlete's coach gets the same 404 as a missing athlete (R1).
		if (caller.role() != Role.COACH || !roster.coaches(caller.id(), athleteId)) {
			throw new ResourceNotFound();
		}
		var logs = tracked.findByAthleteId(athleteId)
			.stream()
			.collect(Collectors.toMap(TrackedSession::plannedSessionId, Function.identity()));
		var planned = schedule.assignedBy(caller.id(), athleteId)
			.stream()
			.sorted(Comparator.comparing(PlannedSessionView::on))
			.toList();
		var marked = shortSets.marked(athleteId, planned);
		var today = LocalDate.now(clock);
		var sessions = new ArrayList<Session>();
		var statuses = new ArrayList<SessionStatus>();
		for (var plannedSession : planned) {
			var session = new Session(plannedSession.assignmentId(), plannedSession.week(), plannedSession.on(),
					Optional.ofNullable(logs.get(plannedSession.id())).map(TrackedSession::log));
			sessions.add(session);
			statuses.add(new SessionStatus(plannedSession.id(), session.cycleId(), session.week(), session.on(),
					AdherenceRule.status(session, marked.contains(plannedSession.id()), today).orElse(null)));
		}
		return new AthleteAdherence(AdherenceRule.perCycle(sessions, today), List.copyOf(statuses));
	}

	record AthleteAdherence(List<CycleAdherence> cycles, List<SessionStatus> sessions) {
	}

	/** @param status null for a session today or later that is not done yet */
	record SessionStatus(UUID plannedSessionId, UUID cycleId, int week, LocalDate on, Status status) {
	}

}
