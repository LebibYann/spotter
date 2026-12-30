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
 * the athlete logs it or the coach edits it by hand (R2, D31). Logging (#13) sets {@code loggedAt}; a
 * hand edit sets {@code editedAt}.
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

	@Column(nullable = false)
	private boolean moved;

	protected AthletePlanSession() {
	}

	AthletePlanSession(Assignment assignment, int version, DatedSession dated) {
		this.id = UUID.randomUUID();
		this.assignmentId = assignment.id();
		this.athleteId = assignment.athleteId();
		this.programId = assignment.programId();
		this.week = dated.week();
		this.session = dated.session();
		take(version, dated);
	}

	/**
	 * Takes a new version's content and date (R2). Only {@link VersionMove} decides when. The athlete
	 * sees that it moved (D38).
	 */
	void moveTo(int version, DatedSession dated) {
		take(version, dated);
		this.moved = true;
	}

	private void take(int version, DatedSession dated) {
		this.version = version;
		this.plannedOn = dated.on();
		this.content = dated.content();
	}

	/**
	 * The coach's own version of this session for this athlete. New versions leave it as edited (D31).
	 * It counts as made against {@code latestVersion}, so only a later version flags it.
	 */
	void editByHand(int latestVersion, PlannedSession content, Instant at) {
		this.version = latestVersion;
		this.content = content;
		this.editedAt = at;
		// The coach's content is no version's, so dropping the edit later must not show a stale move.
		this.moved = false;
	}

	/** The session follows new versions again (R2). */
	void dropEdit() {
		this.editedAt = null;
	}

	/** An edit made before the program's latest version: that version left it as it was (D31). */
	boolean behind(int latestVersion) {
		return editedAt != null && loggedAt == null && version < latestVersion;
	}

	/** From now on new versions leave this session as it is (R2). The first log time stays. */
	void markLogged(Instant at) {
		if (loggedAt == null) {
			loggedAt = at;
		}
	}

	UUID id() {
		return id;
	}

	UUID assignmentId() {
		return assignmentId;
	}

	UUID programId() {
		return programId;
	}

	boolean logged() {
		return loggedAt != null;
	}

	VersionMove.Current current() {
		return new VersionMove.Current(id, week, session, plannedOn, loggedAt != null, editedAt != null);
	}

	PlannedSessionView view() {
		var exercises = content.exercises().stream()
			.map(e -> new PlannedExerciseView(e.exerciseId(), e.sets(), e.reps(), e.restSeconds(), e.loadType(),
				e.loadValue(), e.note()))
			.toList();
		return new PlannedSessionView(id, assignmentId, programId, version, week, session, plannedOn, exercises, loggedAt != null,
			editedAt != null, moved && loggedAt == null && editedAt == null ? version : null, content.title(), content.note());
	}

}
