package io.github.lebibyann.spotter.tracking.internal;

import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.CycleAdherence;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.Status;
import io.github.lebibyann.spotter.tracking.internal.AdherenceService.SessionStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AdherenceController {

	private final AdherenceService adherence;

	AdherenceController(AdherenceService adherence) {
		this.adherence = adherence;
	}

	@GetMapping("/api/v1/athletes/{athleteId}/adherence")
	AthleteAdherence of(CurrentUser me, @PathVariable UUID athleteId) {
		var found = adherence.of(me, athleteId);
		return new AthleteAdherence(found.cycles().stream().map(CycleView::of).toList(),
				found.sessions().stream().map(SessionView::of).toList());
	}

	/** @param sessions every planned session of the coach's plans, in date order, with its status */
	record AthleteAdherence(List<CycleView> cycles, List<SessionView> sessions) {
	}

	/** One cycle: for now, one assignment of a program. */
	record CycleView(UUID assignmentId, int done, int planned, List<WeekView> weeks) {

		static CycleView of(CycleAdherence cycle) {
			return new CycleView(cycle.cycleId(), cycle.adherence().done(), cycle.adherence().planned(),
					cycle.weeks().stream()
						.map(week -> new WeekView(week.week(), week.adherence().done(), week.adherence().planned()))
						.toList());
		}

	}

	record WeekView(int week, int done, int planned) {
	}

	/** {@code status} is null for a session today or later that is not done yet. */
	record SessionView(UUID plannedSessionId, UUID assignmentId, int week, LocalDate on, Status status) {

		static SessionView of(SessionStatus session) {
			return new SessionView(session.plannedSessionId(), session.cycleId(), session.week(), session.on(),
					session.status());
		}

	}

}
