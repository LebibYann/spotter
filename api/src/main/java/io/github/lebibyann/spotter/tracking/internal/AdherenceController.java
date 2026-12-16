package io.github.lebibyann.spotter.tracking.internal;

import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.CycleAdherence;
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
		return new AthleteAdherence(adherence.of(me, athleteId).stream().map(CycleView::of).toList());
	}

	record AthleteAdherence(List<CycleView> cycles) {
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

}
