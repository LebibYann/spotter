package io.github.lebibyann.spotter.exercises.internal;

import io.github.lebibyann.spotter.exercises.ExerciseCatalog;
import io.github.lebibyann.spotter.exercises.ExerciseType;
import io.github.lebibyann.spotter.exercises.ExerciseView;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.ErrorResponseException;

/**
 * The shared library, which everyone reads, and each coach's own exercises, which only that coach
 * reads and changes. A shared exercise or another coach's answers 404 to a change (R1).
 */
@Service
@Transactional(readOnly = true)
class ExerciseLibrary implements ExerciseCatalog {

	private final ExerciseRepository exercises;

	ExerciseLibrary(ExerciseRepository exercises) {
		this.exercises = exercises;
	}

	List<Exercise> list(CurrentUser caller, String query) {
		var coachId = caller.role() == Role.COACH ? caller.id() : null;
		return exercises.findVisible(coachId, "%" + escapeLike(query.toLowerCase(Locale.ROOT)) + "%");
	}

	@Transactional
	UUID create(CurrentUser caller, String name, ExerciseType type) {
		requireCoach(caller);
		return exercises.save(new Exercise(caller.id(), name, type)).id();
	}

	@Transactional
	Exercise update(CurrentUser caller, UUID id, String name, ExerciseType type) {
		var exercise = own(caller, id);
		exercise.change(name, type);
		return exercise;
	}

	@Transactional
	void delete(CurrentUser caller, UUID id) {
		exercises.delete(own(caller, id));
	}

	@Override
	public boolean allVisibleTo(UUID coachId, Set<UUID> exerciseIds) {
		return exerciseIds.isEmpty() || exercises.countVisible(coachId, exerciseIds) == exerciseIds.size();
	}

	@Override
	public Map<UUID, ExerciseView> find(Set<UUID> ids) {
		return exercises.findAllById(ids).stream()
			.map(Exercise::view)
			.collect(Collectors.toMap(ExerciseView::id, Function.identity()));
	}

	private Exercise own(CurrentUser caller, UUID id) {
		requireCoach(caller);
		return exercises.findByIdAndCoachId(id, caller.id()).orElseThrow(ResourceNotFound::new);
	}

	/** Only a coach writes. The role says nothing about any one exercise, so 403 reveals nothing (R1). */
	private static void requireCoach(CurrentUser caller) {
		if (caller.role() != Role.COACH) {
			throw new ErrorResponseException(HttpStatus.FORBIDDEN);
		}
	}

	private static String escapeLike(String text) {
		return text.replace("!", "!!").replace("%", "!%").replace("_", "!_");
	}

}
