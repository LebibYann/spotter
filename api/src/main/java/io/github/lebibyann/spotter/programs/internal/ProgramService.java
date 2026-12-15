package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.exercises.ExerciseCatalog;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;

/**
 * A coach writes a draft and publishes it as frozen versions (D6). Every read goes through the
 * caller's id, so another coach's program answers 404 (R1).
 */
@Service
@Transactional(readOnly = true)
class ProgramService {

	private final ProgramRepository programs;
	private final ProgramVersionRepository versions;
	private final ExerciseCatalog catalog;
	private final AthletePlans plans;
	private final Clock clock;

	ProgramService(ProgramRepository programs, ProgramVersionRepository versions, ExerciseCatalog catalog,
			AthletePlans plans, Clock clock) {
		this.programs = programs;
		this.versions = versions;
		this.catalog = catalog;
		this.plans = plans;
		this.clock = clock;
	}

	@Transactional
	UUID create(CurrentUser caller, String name) {
		requireCoach(caller);
		return programs.save(new Program(caller.id(), name)).id();
	}

	List<ProgramRepository.Summary> list(CurrentUser caller) {
		requireCoach(caller);
		return programs.findSummaries(caller.id());
	}

	Program get(CurrentUser caller, UUID id) {
		requireCoach(caller);
		return programs.findByIdAndCoachId(id, caller.id()).orElseThrow(ResourceNotFound::new);
	}

	List<ProgramVersion> versions(CurrentUser caller, UUID id) {
		return versions.findByProgramIdOrderByNumber(get(caller, id).id());
	}

	ProgramVersion version(CurrentUser caller, UUID id, int number) {
		return versions.findByProgramIdAndNumber(get(caller, id).id(), number).orElseThrow(ResourceNotFound::new);
	}

	/** Replaces the whole draft, provided it is still at the revision the caller read. */
	@Transactional
	Program replaceDraft(CurrentUser caller, UUID id, long readAtRevision, Plan draft) {
		var program = get(caller, id);
		if (program.revision() != readAtRevision) {
			throw conflict("The draft changed since revision " + readAtRevision + ". Read it again.");
		}
		requireUsableExercises(caller, draft);
		program.replaceDraft(draft);
		try {
			return programs.saveAndFlush(program);
		}
		catch (OptimisticLockingFailureException concurrentWrite) {
			throw conflict("The draft changed since revision " + readAtRevision + ". Read it again.");
		}
	}

	/**
	 * Freezes the draft as the next version. A draft revision is published once: a second attempt,
	 * simultaneous or not, answers 409 (D7). The athletes' plans move to the new version in the same
	 * transaction (R2).
	 */
	@Transactional
	ProgramVersion publish(CurrentUser caller, UUID id) {
		requireCoach(caller);
		// Locked, so an assignment made meanwhile is either moved here or copies this version.
		var program = programs.findForUpdate(id, caller.id()).orElseThrow(ResourceNotFound::new);
		versions.findByProgramIdAndDraftRevision(program.id(), program.revision()).ifPresent(published -> {
			throw alreadyPublished(published.number());
		});
		requireUsableExercises(caller, program.draft());
		var next = versions.latestNumber(program.id()) + 1;
		ProgramVersion version;
		try {
			version = versions.saveAndFlush(new ProgramVersion(program, next, clock.instant()));
		}
		catch (DataIntegrityViolationException simultaneousPublication) {
			throw conflict("Another publication of this program finished first. Read it again.");
		}
		plans.follow(version);
		return version;
	}

	/** An unknown exercise, or another coach's, cannot be planned. */
	private void requireUsableExercises(CurrentUser caller, Plan plan) {
		if (!catalog.allVisibleTo(caller.id(), plan.exerciseIds())) {
			throw new ErrorResponseException(HttpStatus.BAD_REQUEST,
				ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "The draft uses an unknown exercise."), null);
		}
	}

	/** Only a coach writes programs. The role says nothing about any one program, so 403 reveals nothing (R1). */
	private static void requireCoach(CurrentUser caller) {
		if (caller.role() != Role.COACH) {
			throw new ErrorResponseException(HttpStatus.FORBIDDEN);
		}
	}

	private static ErrorResponseException alreadyPublished(int number) {
		return conflict("This draft is already published as version " + number + ".");
	}

	private static ErrorResponseException conflict(String detail) {
		return new ErrorResponseException(HttpStatus.CONFLICT,
			ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, detail), null);
	}

}
