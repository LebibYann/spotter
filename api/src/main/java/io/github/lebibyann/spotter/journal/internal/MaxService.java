package io.github.lebibyann.spotter.journal.internal;

import io.github.lebibyann.spotter.journal.Maxes;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Every query takes the athlete id; callers check who may ask for it (R1). */
@Service
@Transactional(readOnly = true)
class MaxService implements Maxes {

	private final MaxEntryRepository entries;

	MaxService(MaxEntryRepository entries) {
		this.entries = entries;
	}

	@Override
	public Optional<BigDecimal> current(UUID athleteId, UUID exerciseId) {
		return currentEntry(athleteId, exerciseId).map(MaxEntry::kg);
	}

	@Override
	@Transactional
	public void considerSet(UUID athleteId, UUID exerciseId, BigDecimal kg, int reps, LocalDate on) {
		EstimatedMax.replacing(current(athleteId, exerciseId), kg, reps)
			.ifPresent(estimate -> entries.save(new MaxEntry(athleteId, exerciseId, estimate, on, MaxSource.ESTIMATED)));
	}

	@Transactional
	MaxEntry recordTest(UUID athleteId, UUID exerciseId, BigDecimal kg, LocalDate testedOn) {
		return entries.save(new MaxEntry(athleteId, exerciseId, kg, testedOn, MaxSource.TESTED));
	}

	List<MaxEntry> currentPerExercise(UUID athleteId) {
		return entries.findCurrentByAthleteId(athleteId);
	}

	List<MaxEntry> history(UUID athleteId, UUID exerciseId) {
		return entries.findByAthleteIdAndExerciseIdOrderByRecordedOnDescIdDesc(athleteId, exerciseId);
	}

	/** Every exercise's maxes, newest first. */
	List<MaxEntry> history(UUID athleteId) {
		return entries.findByAthleteIdOrderByRecordedOnDescIdDesc(athleteId);
	}

	private Optional<MaxEntry> currentEntry(UUID athleteId, UUID exerciseId) {
		return entries.findFirstByAthleteIdAndExerciseIdOrderByRecordedOnDescIdDesc(athleteId, exerciseId);
	}

}
