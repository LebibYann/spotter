package io.github.lebibyann.spotter.exercises;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Reads the exercise library for other modules (boundary 2). */
public interface ExerciseCatalog {

	/**
	 * Whether every id names a shared exercise or one of this coach's own. An unknown id, or another
	 * coach's, makes it false. An empty set is true.
	 */
	boolean allVisibleTo(UUID coachId, Set<UUID> exerciseIds);

	/** The exercises with these ids, whoever owns them. An unknown id is left out of the map. */
	Map<UUID, ExerciseView> find(Set<UUID> ids);

}
