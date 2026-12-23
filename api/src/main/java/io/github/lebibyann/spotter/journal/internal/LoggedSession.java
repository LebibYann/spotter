package io.github.lebibyann.spotter.journal.internal;

import io.github.lebibyann.spotter.programs.PlannedSessionView;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * What an athlete did for one planned session. It keeps the version that session followed when it was
 * logged, even after a correction (R2, R6).
 */
@Entity
@Table(name = "logged_session")
class LoggedSession {

	@Id
	private UUID id;

	@Column(name = "athlete_id", nullable = false, updatable = false)
	private UUID athleteId;

	@Column(name = "planned_session_id", nullable = false, updatable = false)
	private UUID plannedSessionId;

	@Column(name = "program_id", nullable = false, updatable = false)
	private UUID programId;

	@Column(name = "version_number", nullable = false, updatable = false)
	private int version;

	@Column(name = "planned_on", nullable = false, updatable = false)
	private LocalDate plannedOn;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false)
	private List<LoggedSet> sets;

	@Column(name = "logged_at", nullable = false, updatable = false)
	private Instant loggedAt;

	@Column(name = "corrected_at")
	private Instant correctedAt;

	protected LoggedSession() {
	}

	LoggedSession(UUID athleteId, PlannedSessionView planned, List<LoggedSet> sets, Instant loggedAt) {
		this.id = UUID.randomUUID();
		this.athleteId = athleteId;
		this.plannedSessionId = planned.id();
		this.programId = planned.programId();
		this.version = planned.version();
		this.plannedOn = planned.on();
		this.sets = List.copyOf(sets);
		this.loggedAt = loggedAt;
	}

	/** Replaces the sets. Only {@link CorrectionWindow} decides whether it is still allowed (R6). */
	void correct(List<LoggedSet> sets, Instant at) {
		this.sets = List.copyOf(sets);
		this.correctedAt = at;
	}

	UUID id() {
		return id;
	}

	UUID plannedSessionId() {
		return plannedSessionId;
	}

	UUID programId() {
		return programId;
	}

	int version() {
		return version;
	}

	LocalDate plannedOn() {
		return plannedOn;
	}

	List<LoggedSet> sets() {
		return sets;
	}

	Instant loggedAt() {
		return loggedAt;
	}

	Instant correctedAt() {
		return correctedAt;
	}

}
