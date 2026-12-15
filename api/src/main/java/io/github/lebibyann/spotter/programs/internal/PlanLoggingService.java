package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.programs.PlanLogging;
import io.github.lebibyann.spotter.programs.PlannedSessionView;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Marks planned sessions logged, in step with publications and hand edits (R2, D31). */
@Service
class PlanLoggingService implements PlanLogging {

	private final EntityManager entities;
	private final AthletePlanSessionRepository sessions;

	PlanLoggingService(EntityManager entities, AthletePlanSessionRepository sessions) {
		this.entities = entities;
		this.sessions = sessions;
	}

	/**
	 * Locks the program first, as publishing, assigning and editing do, then the session: the same order,
	 * so no deadlock. A publication or a hand edit either finishes before, and the log links to what it
	 * planned, or waits for this transaction and finds the session logged. Locking the session too makes a
	 * concurrent assignment that deletes it answer empty here instead of failing the update.
	 */
	@Override
	@Transactional
	public Optional<PlannedSessionView> markLogged(UUID athleteId, UUID plannedSessionId, Instant loggedAt) {
		// Only a session of this athlete's plan finds its program, so the session lock below needs no athlete (R1).
		var program = entities.createQuery("""
			select p from Program p
			where p.id = (select s.programId from AthletePlanSession s where s.id = :id and s.athleteId = :athleteId)
			""", Program.class)
			.setParameter("id", plannedSessionId)
			.setParameter("athleteId", athleteId)
			.setLockMode(LockModeType.PESSIMISTIC_WRITE)
			.getResultStream()
			.findFirst();
		if (program.isEmpty()) {
			return Optional.empty();
		}
		return sessions.findForUpdate(plannedSessionId).map(session -> {
			session.markLogged(loggedAt);
			return session.view();
		});
	}

}
