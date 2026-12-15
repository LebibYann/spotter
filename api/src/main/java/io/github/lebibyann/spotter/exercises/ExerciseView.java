package io.github.lebibyann.spotter.exercises;

import java.util.UUID;

/** An exercise as other modules see it. */
public record ExerciseView(UUID id, String name, ExerciseType type) {
}
