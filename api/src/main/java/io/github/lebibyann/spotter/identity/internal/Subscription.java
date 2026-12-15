package io.github.lebibyann.spotter.identity.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.UUID;

/**
 * An athlete's request to be coached (D30). It moves from pending to active or declined, and from
 * active to ended; nothing leaves declined or ended.
 */
@Entity
class Subscription {

	enum Status {
		PENDING, ACTIVE, DECLINED, ENDED
	}

	@Id
	private UUID id;

	@Column(name = "athlete_id", nullable = false, updatable = false)
	private UUID athleteId;

	@Column(name = "coach_id", nullable = false, updatable = false)
	private UUID coachId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private Status status;

	@Column(name = "requested_at", nullable = false, updatable = false)
	private Instant requestedAt;

	@Column(name = "started_at")
	private Instant startedAt;

	@Column(name = "declined_at")
	private Instant declinedAt;

	@Column(name = "ended_at")
	private Instant endedAt;

	protected Subscription() {
	}

	Subscription(UUID athleteId, UUID coachId, Instant requestedAt) {
		this.id = UUID.randomUUID();
		this.athleteId = athleteId;
		this.coachId = coachId;
		this.status = Status.PENDING;
		this.requestedAt = requestedAt;
	}

	/** @return false, changing nothing, unless the subscription was pending */
	boolean start(Instant now) {
		if (status != Status.PENDING) {
			return false;
		}
		status = Status.ACTIVE;
		startedAt = now;
		return true;
	}

	/** @return false, changing nothing, unless the subscription was pending */
	boolean decline(Instant now) {
		if (status != Status.PENDING) {
			return false;
		}
		status = Status.DECLINED;
		declinedAt = now;
		return true;
	}

	/** @return false, changing nothing, unless the subscription was active */
	boolean end(Instant now) {
		if (status != Status.ACTIVE) {
			return false;
		}
		status = Status.ENDED;
		endedAt = now;
		return true;
	}

	UUID id() {
		return id;
	}

	UUID athleteId() {
		return athleteId;
	}

	UUID coachId() {
		return coachId;
	}

	Status status() {
		return status;
	}

	Instant requestedAt() {
		return requestedAt;
	}

	Instant startedAt() {
		return startedAt;
	}

	Instant declinedAt() {
		return declinedAt;
	}

	Instant endedAt() {
		return endedAt;
	}

}
