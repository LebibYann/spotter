package io.github.lebibyann.spotter.programs.internal;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ProgramRepository extends JpaRepository<Program, UUID> {

	Optional<Program> findByIdAndCoachId(UUID id, UUID coachId);

	/** Locks the program until the transaction ends, so publishing and assigning take turns (R2). */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Program p where p.id = :id and p.coachId = :coachId")
	Optional<Program> findForUpdate(UUID id, UUID coachId);

	/** The coach's programs by name, each with its latest version number, null before the first. */
	@Query("""
		select new io.github.lebibyann.spotter.programs.internal.ProgramRepository$Summary(
			p.id, p.name, (select max(v.number) from ProgramVersion v where v.programId = p.id))
		from Program p
		where p.coachId = :coachId
		order by lower(p.name), p.id
		""")
	List<Summary> findSummaries(UUID coachId);

	record Summary(UUID id, String name, Integer latestVersion) {
	}

}
