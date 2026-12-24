package io.github.lebibyann.spotter.journal.internal;

import io.github.lebibyann.spotter.journal.internal.SessionLogService.Target;
import io.github.lebibyann.spotter.programs.PlannedSessionView;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * What an athlete did for one planned session. It keeps the version that session followed when it was
 * logged, even after a correction (R2, R6), and the target each exercise had then, so a later max never
 * changes it (R3, R9).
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

	// Null for a log made before targets were stored.
	@JdbcTypeCode(SqlTypes.JSON)
	@Column(updatable = false)
	private List<PlannedTarget> targets;

	@Column(name = "logged_at", nullable = false, updatable = false)
	private Instant loggedAt;

	@Column(name = "corrected_at")
	private Instant correctedAt;

	protected LoggedSession() {
	}

	/** @param targets one per planned exercise, in the session's order: what the athlete was given */
	LoggedSession(UUID athleteId, PlannedSessionView planned, List<LoggedSet> sets, List<PlannedTarget> targets,
			Instant loggedAt) {
		this.id = UUID.randomUUID();
		this.athleteId = athleteId;
		this.plannedSessionId = planned.id();
		this.programId = planned.programId();
		this.version = planned.version();
		this.plannedOn = planned.on();
		this.sets = List.copyOf(sets);
		this.targets = List.copyOf(targets);
		this.loggedAt = loggedAt;
	}

	/**
	 * The target the planned exercise at {@code index} had when the session was logged. Empty for a log
	 * made before targets were stored.
	 */
	Optional<Target> targetAt(int index, UUID exerciseId) {
		if (targets == null || index >= targets.size() || !targets.get(index).exerciseId().equals(exerciseId)) {
			return Optional.empty();
		}
		return Optional.of(targets.get(index).target());
	}

	/** Replaces the sets; the targets stay those the athlete was given (R9). Only {@link CorrectionWindow} decides whether it is still allowed (R6). */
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

	/** One planned exercise's target, stored with the log. */
	record PlannedTarget(UUID exerciseId, Target target) {
	}

}
