package io.github.lebibyann.spotter.journal.internal;

import io.github.lebibyann.spotter.journal.internal.MaxController.MaxView;
import io.github.lebibyann.spotter.journal.internal.SessionLogController.Sessions;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** An athlete's maxes and logged sessions for their coach, shaped like the athlete's own endpoints. */
@RestController
@RequestMapping("/api/v1/athletes/{athleteId}")
class CoachReadController {

	private final CoachReadService reads;

	CoachReadController(CoachReadService reads) {
		this.reads = reads;
	}

	@GetMapping("/sessions")
	Sessions sessions(CurrentUser me, @PathVariable UUID athleteId, @RequestParam LocalDate from,
			@RequestParam LocalDate to) {
		return new Sessions(reads.sessions(me, athleteId, from, to));
	}

	@GetMapping("/maxes")
	AthleteMaxes maxes(CurrentUser me, @PathVariable UUID athleteId) {
		var maxes = reads.maxes(me, athleteId);
		return new AthleteMaxes(views(maxes.current()), views(maxes.history()));
	}

	private static List<MaxView> views(List<MaxEntry> entries) {
		return entries.stream().map(MaxView::of).toList();
	}

	record AthleteMaxes(List<MaxView> current, List<MaxView> history) {
	}

}
