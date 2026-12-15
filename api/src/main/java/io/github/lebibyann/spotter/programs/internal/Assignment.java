package io.github.lebibyann.spotter.programs.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** A program assigned to one athlete from a start date (D31). Its sessions are {@link AthletePlanSession} rows. */
@Entity
@Table(name = "assignment")
class Assignment {

	@Id
	private UUID id;

	@Column(name = "program_id", nullable = false, updatable = false)
	private UUID programId;

	@Column(name = "coach_id", nullable = false, updatable = false)
	private UUID coachId;

	@Column(name = "athlete_id", nullable = false, updatable = false)
	private UUID athleteId;

	@Column(name = "start_on", nullable = false, updatable = false)
	private LocalDate startOn;

	@Column(name = "end_on")
	private LocalDate endOn;

	@Column(name = "detached_at")
	private Instant detachedAt;

	@Column(name = "assigned_at", nullable = false, updatable = false)
	private Instant assignedAt;

	protected Assignment() {
	}

	Assignment(UUID programId, UUID coachId, UUID athleteId, LocalDate startOn, Instant assignedAt) {
		this.id = UUID.randomUUID();
		this.programId = programId;
		this.coachId = coachId;
		this.athleteId = athleteId;
		this.startOn = startOn;
		this.assignedAt = assignedAt;
	}

	UUID id() {
		return id;
	}

	UUID programId() {
		return programId;
	}

	UUID athleteId() {
		return athleteId;
	}

	LocalDate startOn() {
		return startOn;
	}

	Optional<LocalDate> endOn() {
		return Optional.ofNullable(endOn);
	}

	/** A later assignment takes over from this day. */
	void endFrom(LocalDate day) {
		this.endOn = day;
	}

	/** The subscription ended: the athlete keeps the plan, which stops following new versions (D30). */
	void detach(Instant at) {
		this.detachedAt = at;
	}

	boolean detached() {
		return detachedAt != null;
	}

}
