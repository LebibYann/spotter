package io.github.lebibyann.spotter.journal.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface MaxEntryRepository extends JpaRepository<MaxEntry, Long> {

	/** Newest first: the first entry is the current max. */
	List<MaxEntry> findByAthleteIdAndExerciseIdOrderByRecordedOnDescIdDesc(UUID athleteId, UUID exerciseId);

	List<MaxEntry> findByAthleteIdOrderByRecordedOnDescIdDesc(UUID athleteId);

	Optional<MaxEntry> findFirstByAthleteIdAndExerciseIdOrderByRecordedOnDescIdDesc(UUID athleteId,
			UUID exerciseId);

	void deleteByLoggedSessionId(UUID loggedSessionId);

	@Query(nativeQuery = true, value = """
		select distinct on (exercise_id) *
		from athlete_max
		where athlete_id = :athleteId
		order by exercise_id, recorded_on desc, id desc
		""")
	List<MaxEntry> findCurrentByAthleteId(UUID athleteId);

}
