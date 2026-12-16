package io.github.lebibyann.spotter.tracking.internal;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface TrackedSessionRepository extends JpaRepository<TrackedSession, UUID> {

	List<TrackedSession> findByAthleteId(UUID athleteId);

	/**
	 * Keeps the latest count for the session, whether the first log or a correction. Flushes the
	 * journal's pending change first, so both rows are written in the order the journal locks them.
	 */
	@Modifying(flushAutomatically = true)
	@Query(nativeQuery = true, value = """
		insert into tracked_session (planned_session_id, athlete_id, sets_logged, sets_planned)
		values (:plannedSessionId, :athleteId, :setsLogged, :setsPlanned)
		on conflict (planned_session_id)
		do update set sets_logged = excluded.sets_logged, sets_planned = excluded.sets_planned
		""")
	void keep(UUID plannedSessionId, UUID athleteId, int setsLogged, int setsPlanned);

}
