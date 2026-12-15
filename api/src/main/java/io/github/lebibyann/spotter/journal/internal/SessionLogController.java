package io.github.lebibyann.spotter.journal.internal;

import io.github.lebibyann.spotter.journal.internal.SessionLogService.AthleteSession;
import io.github.lebibyann.spotter.journal.internal.SessionLogService.LogView;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** The athlete's own sessions and logs. The caller is the athlete: no id in the path can point at someone else (R1). */
@RestController
@RequestMapping("/api/v1/athlete/sessions")
class SessionLogController {

	private final SessionLogService sessions;

	SessionLogController(SessionLogService sessions) {
		this.sessions = sessions;
	}

	@GetMapping
	Sessions sessions(CurrentUser me, @RequestParam LocalDate from, @RequestParam LocalDate to) {
		return new Sessions(sessions.sessions(athlete(me), from, to));
	}

	@PostMapping("/{plannedSessionId}/log")
	ResponseEntity<LogView> log(CurrentUser me, @PathVariable UUID plannedSessionId, @Valid @RequestBody Sets body) {
		var log = sessions.log(athlete(me), plannedSessionId, body.sets());
		return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequest().build().toUri()).body(log);
	}

	@PutMapping("/{plannedSessionId}/log")
	LogView correct(CurrentUser me, @PathVariable UUID plannedSessionId, @Valid @RequestBody Sets body) {
		return sessions.correct(athlete(me), plannedSessionId, body.sets());
	}

	// Only an athlete logs sessions. Any other caller gets the same 404 as a missing resource (R1).
	private static UUID athlete(CurrentUser me) {
		if (me.role() != Role.ATHLETE) {
			throw new ResourceNotFound();
		}
		return me.id();
	}

	/** The size limit only keeps one request bounded. */
	record Sets(@NotNull @Size(min = 1, max = 200) List<@NotNull @Valid LoggedSet> sets) {
	}

	record Sessions(List<AthleteSession> sessions) {
	}

}
