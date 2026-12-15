package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.exercises.ExerciseCatalog;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponseException;

/** An unknown exercise, or another coach's, cannot be planned: not in a draft, nor in an athlete's session. */
@Component
class UsableExercises {

	private final ExerciseCatalog catalog;

	UsableExercises(ExerciseCatalog catalog) {
		this.catalog = catalog;
	}

	void require(CurrentUser coach, Set<UUID> exerciseIds) {
		if (!catalog.allVisibleTo(coach.id(), exerciseIds)) {
			throw new ErrorResponseException(HttpStatus.BAD_REQUEST,
				ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "The plan uses an unknown exercise."), null);
		}
	}

}
