package io.github.lebibyann.spotter.exercises.internal;

import io.github.lebibyann.spotter.exercises.ExerciseType;
import io.github.lebibyann.spotter.exercises.ExerciseView;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

/** A shared exercise when {@code coachId} is null, otherwise one coach's own. */
@Entity
@Table(name = "exercise")
class Exercise {

	@Id
	private UUID id;

	private String name;

	@Enumerated(EnumType.STRING)
	private ExerciseType type;

	private UUID coachId;

	protected Exercise() {
	}

	Exercise(UUID coachId, String name, ExerciseType type) {
		this.id = UUID.randomUUID();
		this.coachId = coachId;
		this.name = name;
		this.type = type;
	}

	UUID id() {
		return id;
	}

	boolean shared() {
		return coachId == null;
	}

	void change(String name, ExerciseType type) {
		this.name = name;
		this.type = type;
	}

	ExerciseView view() {
		return new ExerciseView(id, name, type);
	}

}
