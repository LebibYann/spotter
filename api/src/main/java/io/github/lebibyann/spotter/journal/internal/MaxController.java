package io.github.lebibyann.spotter.journal.internal;

import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** The athlete's own maxes. The caller is the athlete: no id in the path can point at someone else (R1). */
@RestController
@RequestMapping("/api/v1/athlete/maxes")
class MaxController {

	private final MaxService maxes;

	MaxController(MaxService maxes) {
		this.maxes = maxes;
	}

	@PostMapping
	ResponseEntity<MaxView> recordTest(CurrentUser me, @Valid @RequestBody TestedMax body) {
		var entry = maxes.recordTest(athlete(me), body.exerciseId(), body.kg(), body.testedOn());
		var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{exerciseId}")
			.buildAndExpand(entry.exerciseId()).toUri();
		return ResponseEntity.created(location).body(MaxView.of(entry));
	}

	@GetMapping
	List<MaxView> current(CurrentUser me) {
		return maxes.currentPerExercise(athlete(me)).stream().map(MaxView::of).toList();
	}

	@GetMapping("/{exerciseId}")
	List<MaxView> history(CurrentUser me, @PathVariable UUID exerciseId) {
		return maxes.history(athlete(me), exerciseId).stream().map(MaxView::of).toList();
	}

	// Only an athlete has maxes. Any other caller gets the same 404 as a missing resource (R1).
	private static UUID athlete(CurrentUser me) {
		if (me.role() != Role.ATHLETE) {
			throw new ResourceNotFound();
		}
		return me.id();
	}

	record TestedMax(
		@NotNull UUID exerciseId,
		@NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 4, fraction = 2) BigDecimal kg,
		@NotNull LocalDate testedOn) {
	}

	record MaxView(UUID exerciseId, BigDecimal kg, LocalDate on, MaxSource source) {

		static MaxView of(MaxEntry entry) {
			return new MaxView(entry.exerciseId(), entry.kg(), entry.recordedOn(), entry.source());
		}

	}

}
