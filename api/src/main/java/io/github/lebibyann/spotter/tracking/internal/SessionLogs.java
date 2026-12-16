package io.github.lebibyann.spotter.tracking.internal;

import io.github.lebibyann.spotter.journal.SessionCorrected;
import io.github.lebibyann.spotter.journal.SessionLogged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the sets logged per session from the journal's events (D11). A correction within 72 h replaces
 * the count; after that the log is locked and no event comes (R6, D37).
 */
@Component
class SessionLogs {

	private final TrackedSessionRepository tracked;

	SessionLogs(TrackedSessionRepository tracked) {
		this.tracked = tracked;
	}

	@EventListener
	@Transactional
	void on(SessionLogged logged) {
		tracked.keep(logged.plannedSessionId(), logged.athleteId(), logged.setsLogged(), logged.setsPlanned());
	}

	@EventListener
	@Transactional
	void on(SessionCorrected corrected) {
		tracked.keep(corrected.plannedSessionId(), corrected.athleteId(), corrected.setsLogged(),
				corrected.setsPlanned());
	}

}
