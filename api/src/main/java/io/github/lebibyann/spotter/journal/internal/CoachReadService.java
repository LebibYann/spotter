package io.github.lebibyann.spotter.journal.internal;

import io.github.lebibyann.spotter.identity.Roster;
import io.github.lebibyann.spotter.journal.internal.SessionLogService.AthleteSession;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What a coach reads of an athlete they coach now: every max, and the sessions of the plans this coach
 * assigned, so a former coach's sessions stay private. Once the subscription ends, none of it (R1, D30).
 */
@Service
@Transactional(readOnly = true)
class CoachReadService {

	private final Roster roster;
	private final SessionLogService sessions;
	private final MaxService maxes;

	CoachReadService(Roster roster, SessionLogService sessions, MaxService maxes) {
		this.roster = roster;
		this.sessions = sessions;
		this.maxes = maxes;
	}

	List<AthleteSession> sessions(CurrentUser caller, UUID athleteId, LocalDate from, LocalDate to) {
		requireCoachOf(caller, athleteId);
		return sessions.sessionsAssignedBy(caller.id(), athleteId, from, to);
	}

	Maxima maxes(CurrentUser caller, UUID athleteId) {
		requireCoachOf(caller, athleteId);
		return new Maxima(maxes.currentPerExercise(athleteId), maxes.history(athleteId));
	}

	// Any other caller gets the same 404 as a missing athlete (R1).
	private void requireCoachOf(CurrentUser caller, UUID athleteId) {
		if (caller.role() != Role.COACH || !roster.coaches(caller.id(), athleteId)) {
			throw new ResourceNotFound();
		}
	}

	/** @param history every max of every exercise, newest first */
	record Maxima(List<MaxEntry> current, List<MaxEntry> history) {
	}

}
