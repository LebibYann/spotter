package io.github.lebibyann.spotter.exercises.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ExerciseRepository extends JpaRepository<Exercise, UUID> {

	/**
	 * The shared exercises plus the coach's own whose name contains {@code pattern}, a LIKE pattern
	 * that escapes with {@code !}. A null coach gets the shared exercises only.
	 */
	@Query("""
		select e from Exercise e
		where (e.coachId is null or e.coachId = :coachId)
		and lower(e.name) like :pattern escape '!'
		order by lower(e.name), e.id
		""")
	List<Exercise> findVisible(UUID coachId, String pattern);

	Optional<Exercise> findByIdAndCoachId(UUID id, UUID coachId);

	@Query("""
		select count(e) from Exercise e
		where e.id in :ids and (e.coachId is null or e.coachId = :coachId)
		""")
	long countVisible(UUID coachId, Collection<UUID> ids);

}
