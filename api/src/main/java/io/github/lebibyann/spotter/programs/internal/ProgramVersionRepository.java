package io.github.lebibyann.spotter.programs.internal;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Saves and reads versions; it offers no way to change or delete one (boundary 5). */
interface ProgramVersionRepository extends Repository<ProgramVersion, UUID> {

	ProgramVersion saveAndFlush(ProgramVersion version);

	List<ProgramVersion> findByProgramIdOrderByNumber(UUID programId);

	Optional<ProgramVersion> findByProgramIdAndNumber(UUID programId, int number);

	Optional<ProgramVersion> findFirstByProgramIdOrderByNumberDesc(UUID programId);

	Optional<ProgramVersion> findByProgramIdAndDraftRevision(UUID programId, long draftRevision);

	@Query("select coalesce(max(v.number), 0) from ProgramVersion v where v.programId = :programId")
	int latestNumber(UUID programId);

}
