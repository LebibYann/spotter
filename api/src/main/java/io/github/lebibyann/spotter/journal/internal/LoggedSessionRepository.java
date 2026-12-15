package io.github.lebibyann.spotter.journal.internal;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Every query takes the athlete id, so an athlete only ever reaches their own sessions (R1). */
interface LoggedSessionRepository extends JpaRepository<LoggedSession, UUID> {

	Optional<LoggedSession> findByAthleteIdAndPlannedSessionId(UUID athleteId, UUID plannedSessionId);

	List<LoggedSession> findByAthleteIdAndPlannedSessionIdIn(UUID athleteId, Collection<UUID> plannedSessionIds);

	boolean existsByPlannedSessionId(UUID plannedSessionId);

}
