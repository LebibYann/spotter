package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.programs.PlannedSessionView;
import io.github.lebibyann.spotter.programs.internal.AthletePlans.AssignmentView;
import io.github.lebibyann.spotter.programs.internal.AthletePlans.CoachView;
import io.github.lebibyann.spotter.programs.internal.Plan.PlannedSession;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AthletePlanController {

	private final AthletePlans plans;

	AthletePlanController(AthletePlans plans) {
		this.plans = plans;
	}

	@PostMapping("/api/v1/programs/{id}/assignments")
	@ResponseStatus(HttpStatus.CREATED)
	Assigned assign(CurrentUser me, @PathVariable UUID id, @Valid @RequestBody Assign request) {
		return new Assigned(plans.assign(me, id, request.athleteIds(), request.startOn()));
	}

	@GetMapping("/api/v1/athletes/{athleteId}/plan")
	CoachView planOf(CurrentUser me, @PathVariable UUID athleteId) {
		return plans.planOf(me, athleteId);
	}

	/** The same limits as a session of a draft. */
	@PutMapping("/api/v1/athletes/{athleteId}/plan/sessions/{sessionId}")
	PlannedSessionView edit(CurrentUser me, @PathVariable UUID athleteId, @PathVariable UUID sessionId,
			@Valid @RequestBody PlannedSession request) {
		return plans.edit(me, athleteId, sessionId, request);
	}

	@DeleteMapping("/api/v1/athletes/{athleteId}/plan/sessions/{sessionId}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void dropEdit(CurrentUser me, @PathVariable UUID athleteId, @PathVariable UUID sessionId) {
		plans.dropEdit(me, athleteId, sessionId);
	}

	@GetMapping("/api/v1/athlete/plan")
	AthletePlan ownPlan(CurrentUser me) {
		return new AthletePlan(plans.ownPlan(me));
	}

	/** The size limit only keeps one request bounded. */
	record Assign(@NotNull @Size(min = 1, max = 100) List<@NotNull UUID> athleteIds, @NotNull LocalDate startOn) {
	}

	record Assigned(List<AssignmentView> assignments) {
	}

	record AthletePlan(List<PlannedSessionView> sessions) {
	}

}
