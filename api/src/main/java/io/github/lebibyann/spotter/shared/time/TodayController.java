package io.github.lebibyann.spotter.shared.time;

import java.time.Clock;
import java.time.LocalDate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** The day the API calls today, so the web app picks today's session by the same date (D44). */
@RestController
class TodayController {

	private final Clock clock;

	TodayController(Clock clock) {
		this.clock = clock;
	}

	@GetMapping("/api/v1/today")
	Today today() {
		return new Today(LocalDate.now(clock), clock.getZone().getId());
	}

	record Today(LocalDate date, String zone) {
	}
}
