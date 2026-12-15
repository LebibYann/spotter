package io.github.lebibyann.spotter.journal.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** One max in an athlete's history. Entries are never changed; a new one supersedes the last. */
@Entity
@Table(name = "athlete_max")
class MaxEntry {

	// Also breaks ties between entries of the same day: the later insert is the current max.
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "athlete_id", nullable = false, updatable = false)
	private UUID athleteId;

	@Column(name = "exercise_id", nullable = false, updatable = false)
	private UUID exerciseId;

	@Column(nullable = false, updatable = false)
	private BigDecimal kg;

	@Column(name = "recorded_on", nullable = false, updatable = false)
	private LocalDate recordedOn;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false)
	private MaxSource source;

	protected MaxEntry() {
	}

	MaxEntry(UUID athleteId, UUID exerciseId, BigDecimal kg, LocalDate recordedOn, MaxSource source) {
		this.athleteId = athleteId;
		this.exerciseId = exerciseId;
		this.kg = kg;
		this.recordedOn = recordedOn;
		this.source = source;
	}

	UUID exerciseId() {
		return exerciseId;
	}

	BigDecimal kg() {
		return kg;
	}

	LocalDate recordedOn() {
		return recordedOn;
	}

	MaxSource source() {
		return source;
	}

}
