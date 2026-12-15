package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.identity.Roster;
import io.github.lebibyann.spotter.identity.SubscriptionEnded;
import io.github.lebibyann.spotter.programs.PlannedSessionView;
import io.github.lebibyann.spotter.programs.Schedule;
import io.github.lebibyann.spotter.programs.internal.VersionMove.Add;
import io.github.lebibyann.spotter.programs.internal.VersionMove.Drop;
import io.github.lebibyann.spotter.programs.internal.VersionMove.Replace;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;

/**
 * Assigns programs to athletes and keeps each athlete's plan on the latest version (D31, R2). A coach
 * reaches an athlete only while the athlete is subscribed to them (R1, D30).
 */
@Service
@Transactional(readOnly = true)
class AthletePlans implements Schedule {

	private final ProgramRepository programs;
	private final ProgramVersionRepository versions;
	private final AssignmentRepository assignments;
	private final AthletePlanSessionRepository sessions;
	private final Roster roster;
	private final Clock clock;

	AthletePlans(ProgramRepository programs, ProgramVersionRepository versions, AssignmentRepository assignments,
			AthletePlanSessionRepository sessions, Roster roster, Clock clock) {
		this.programs = programs;
		this.versions = versions;
		this.assignments = assignments;
		this.sessions = sessions;
		this.roster = roster;
		this.clock = clock;
	}

	/**
	 * Copies the program's latest version into each athlete's plan from {@code startOn}. Each athlete's
	 * previous assignment ends that day. Nothing is assigned unless every athlete can be.
	 */
	@Transactional
	List<AssignmentView> assign(CurrentUser caller, UUID programId, Collection<UUID> athleteIds, LocalDate startOn) {
		requireRole(caller, Role.COACH);
		// Locked, so a publication waits until these athletes are on the version they get here (R2).
		var program = programs.findForUpdate(programId, caller.id()).orElseThrow(ResourceNotFound::new);
		var athletes = athleteIds.stream().distinct().toList();
		if (!athletes.stream().allMatch(athleteId -> roster.coaches(caller.id(), athleteId))) {
			throw new ResourceNotFound();
		}
		var version = versions.findFirstByProgramIdOrderByNumberDesc(program.id())
			.orElseThrow(() -> conflict("Publish the program before assigning it."));
		var now = clock.instant();
		try {
			return athletes.stream().map(athleteId -> {
				assignments.findByAthleteIdAndEndOnIsNull(athleteId).ifPresent(previous -> {
					previous.endFrom(startOn);
					sessions.deleteNotLoggedFrom(previous.id(), startOn);
				});
				var assignment = assignments.saveAndFlush(new Assignment(program.id(), caller.id(), athleteId, startOn, now));
				sessions.saveAll(SessionDates.of(version.content(), startOn).stream()
					.map(dated -> new AthletePlanSession(assignment, version.number(), dated))
					.toList());
				return new AssignmentView(assignment.id(), athleteId, program.id(), version.number(), startOn);
			}).toList();
		}
		catch (DataIntegrityViolationException simultaneousAssignment) {
			throw conflict("Another assignment for one of these athletes finished first. Try again.");
		}
	}

	/** Moves every plan that follows the program to the version just published (R2). */
	@Transactional
	void follow(ProgramVersion version) {
		var today = LocalDate.now(clock);
		var next = version.content();
		for (var assignment : assignments.findFollowing(version.programId(), today)) {
			var plan = sessions.findByAssignmentId(assignment.id());
			var byId = plan.stream().collect(Collectors.toMap(AthletePlanSession::id, Function.identity()));
			var changes = VersionMove.changes(plan.stream().map(AthletePlanSession::current).toList(),
				SessionDates.of(next, assignment.startOn()), today, assignment.endOn());
			for (var change : changes) {
				switch (change) {
					case Add add -> sessions.save(new AthletePlanSession(assignment, version.number(), add.next()));
					case Replace replace -> byId.get(replace.id()).moveTo(version.number(), replace.next());
					case Drop drop -> sessions.delete(byId.get(drop.id()));
				}
			}
		}
	}

	/** The coach's sessions in the plan of an athlete they coach now. Anyone else gets 404 (R1). */
	List<PlannedSessionView> planOf(CurrentUser caller, UUID athleteId) {
		requireRole(caller, Role.COACH);
		if (!roster.coaches(caller.id(), athleteId)) {
			throw new ResourceNotFound();
		}
		return sessions.findPlanAssignedBy(caller.id(), athleteId).stream().map(AthletePlanSession::view).toList();
	}

	/** The athlete's whole plan, including what a former coach assigned (D30). */
	List<PlannedSessionView> ownPlan(CurrentUser caller) {
		requireRole(caller, Role.ATHLETE);
		return sessions.findPlan(caller.id()).stream().map(AthletePlanSession::view).toList();
	}

	@Override
	public List<PlannedSessionView> plannedFor(UUID athleteId, LocalDate from, LocalDate to) {
		return sessions.findPlanned(athleteId, from, to).stream().map(AthletePlanSession::view).toList();
	}

	/**
	 * The athlete keeps the plan; it stops following the former coach's new versions. The coach's
	 * access ends through {@link Roster} (D30, R1).
	 */
	@EventListener
	@Transactional
	void on(SubscriptionEnded ended) {
		assignments.findByCoachIdAndAthleteIdAndDetachedAtIsNull(ended.coachId(), ended.athleteId())
			.forEach(assignment -> assignment.detach(ended.endedAt()));
	}

	/** The role says nothing about any one athlete or program, so 403 reveals nothing (R1). */
	private static void requireRole(CurrentUser caller, Role role) {
		if (caller.role() != role) {
			throw new ErrorResponseException(HttpStatus.FORBIDDEN);
		}
	}

	private static ErrorResponseException conflict(String detail) {
		return new ErrorResponseException(HttpStatus.CONFLICT,
			ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
	}

	record AssignmentView(UUID id, UUID athleteId, UUID programId, int version, LocalDate startOn) {
	}

}
