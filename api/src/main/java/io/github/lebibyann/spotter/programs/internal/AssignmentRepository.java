package io.github.lebibyann.spotter.programs.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface AssignmentRepository extends JpaRepository<Assignment, UUID> {

	/** The athlete's current assignment: the one no later assignment has taken over from. */
	Optional<Assignment> findByAthleteIdAndEndOnIsNull(UUID athleteId);

	/** The assignments of a program that still follow its new versions (R2). */
	@Query("""
		select a from Assignment a
		where a.programId = :programId and a.detachedAt is null and (a.endOn is null or a.endOn > :today)
		""")
	List<Assignment> findFollowing(UUID programId, LocalDate today);

	List<Assignment> findByCoachIdAndAthleteIdAndDetachedAtIsNull(UUID coachId, UUID athleteId);

}
