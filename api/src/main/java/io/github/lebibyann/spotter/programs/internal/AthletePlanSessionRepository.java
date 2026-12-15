package io.github.lebibyann.spotter.programs.internal;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface AthletePlanSessionRepository extends JpaRepository<AthletePlanSession, UUID> {

	List<AthletePlanSession> findByAssignmentId(UUID assignmentId);

	@Query("""
		select s from AthletePlanSession s
		where s.athleteId = :athleteId
		order by s.plannedOn, s.week, s.session, s.id
		""")
	List<AthletePlanSession> findPlan(UUID athleteId);

	/** Only the sessions of this coach's assignments: another coach's programs stay theirs (R1). */
	@Query("""
		select s from AthletePlanSession s
		where s.athleteId = :athleteId
			and s.assignmentId in (select a.id from Assignment a where a.coachId = :coachId)
		order by s.plannedOn, s.week, s.session, s.id
		""")
	List<AthletePlanSession> findPlanAssignedBy(UUID coachId, UUID athleteId);

	@Query("""
		select s from AthletePlanSession s
		where s.athleteId = :athleteId and s.plannedOn between :from and :to
		order by s.plannedOn, s.week, s.session, s.id
		""")
	List<AthletePlanSession> findPlanned(UUID athleteId, LocalDate from, LocalDate to);

	/** A later assignment takes over: what was not logged from that day goes. Logged sessions stay (R2). */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("""
		delete from AthletePlanSession s
		where s.assignmentId = :assignmentId and s.plannedOn >= :from and s.loggedAt is null
		""")
	void deleteNotLoggedFrom(UUID assignmentId, LocalDate from);

}
