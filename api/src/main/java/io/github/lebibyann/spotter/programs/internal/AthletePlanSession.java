package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.programs.PlannedSessionView;
import io.github.lebibyann.spotter.programs.PlannedSessionView.PlannedExerciseView;
import io.github.lebibyann.spotter.programs.internal.Plan.PlannedSession;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * One session of an athlete's plan: a copy of a version's session, which a new version replaces until
 * the athlete logs it or the coach edits it by hand (R2, D31). Logging (#13) and hand edits (#29) set
 * {@code loggedAt} and {@code editedAt}.
 */
@Entity
@Table(name = "athlete_plan_session")
class AthletePlanSession {

	@Id
	private UUID id;

	@Column(name = "assignment_id", nullable = false, updatable = false)
	private UUID assignmentId;

	@Column(name = "athlete_id", nullable = false, updatable = false)
	private UUID athleteId;

	@Column(name = "program_id", nullable = false, updatable = false)
	private UUID programId;

	@Column(name = "version_number", nullable = false)
	private int version;

	@Column(name = "week_number", nullable = false, updatable = false)
	private int week;

	@Column(name = "session_number", nullable = false, updatable = false)
	private int session;

	@Column(name = "planned_on", nullable = false)
	private LocalDate plannedOn;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(nullable = false)
	private PlannedSession content;

	@Column(name = "logged_at")
	private Instant loggedAt;

	@Column(name = "edited_at")
	private Instant editedAt;

	protected AthletePlanSession() {
	}

	AthletePlanSession(Assignment assignment, int version, DatedSession dated) {
		this.id = UUID.randomUUID();
		this.assignmentId = assignment.id();
		this.athleteId = assignment.athleteId();
		this.programId = assignment.programId();
		this.week = dated.week();
		this.session = dated.session();
		moveTo(version, dated);
	}

	/** Takes a new version's content and date (R2). Only {@link VersionMove} decides when. */
	void moveTo(int version, DatedSession dated) {
		this.version = version;
		this.plannedOn = dated.on();
		this.content = dated.content();
	}

	UUID id() {
		return id;
	}

	VersionMove.Current current() {
		return new VersionMove.Current(id, week, session, plannedOn, loggedAt != null, editedAt != null);
	}

	PlannedSessionView view() {
		var exercises = content.exercises().stream()
			.map(e -> new PlannedExerciseView(e.exerciseId(), e.sets(), e.reps(), e.restSeconds(), e.loadType(),
				e.loadValue()))
			.toList();
		return new PlannedSessionView(id, programId, version, week, session, plannedOn, exercises, loggedAt != null,
			editedAt != null);
	}

}
