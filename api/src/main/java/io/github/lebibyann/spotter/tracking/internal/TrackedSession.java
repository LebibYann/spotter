package io.github.lebibyann.spotter.tracking.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** What tracking keeps of one logged session: sets logged against sets planned (R5). Read only here. */
@Entity
@Table(name = "tracked_session")
class TrackedSession {

	@Id
	@Column(name = "planned_session_id")
	private UUID plannedSessionId;

	@Column(name = "athlete_id", nullable = false)
	private UUID athleteId;

	@Column(name = "sets_logged", nullable = false)
	private int setsLogged;

	@Column(name = "sets_planned", nullable = false)
	private int setsPlanned;

	protected TrackedSession() {
	}

	UUID plannedSessionId() {
		return plannedSessionId;
	}

	AdherenceRule.Log log() {
		return new AdherenceRule.Log(setsLogged, setsPlanned);
	}

}
