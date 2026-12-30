package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.programs.LoadType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The weeks of a draft or of a version, each with its planned sessions, each with its planned
 * exercises. Stored whole as JSON. The size limits only keep one request bounded, except those on the
 * coach's titles and notes, which are the limits the editor shows.
 */
record Plan(@NotNull @Size(max = 52) List<@NotNull @Valid Week> weeks) {

	static final Plan EMPTY = new Plan(List.of());

	Set<UUID> exerciseIds() {
		return weeks.stream()
			.flatMap(week -> week.sessions().stream())
			.flatMap(session -> session.exerciseIds().stream())
			.collect(Collectors.toSet());
	}

	record Week(@NotNull @Size(max = 14) List<@NotNull @Valid PlannedSession> sessions) {
	}

	/** The longest session title, session note and exercise note, in characters. */
	static final int TITLE_MAX = 80;

	static final int SESSION_NOTE_MAX = 1000;

	static final int EXERCISE_NOTE_MAX = 500;

	/**
	 * {@code title} and {@code note} are optional: content stored before they existed has neither, and a
	 * blank one is kept as none.
	 */
	record PlannedSession(@Size(max = TITLE_MAX) String title, @Size(max = SESSION_NOTE_MAX) String note,
			@NotNull @Size(max = 30) List<@NotNull @Valid PlannedExercise> exercises) {

		PlannedSession {
			title = orNull(title);
			note = orNull(note);
		}

		Set<UUID> exerciseIds() {
			return exercises.stream().map(PlannedExercise::exerciseId).collect(Collectors.toSet());
		}

	}

	record PlannedExercise(
		@NotNull UUID exerciseId,
		@NotNull @Min(1) @Max(20) Integer sets,
		@NotNull @Min(1) @Max(100) Integer reps,
		@NotNull @Min(0) @Max(3600) Integer restSeconds,
		@NotNull LoadType loadType,
		@NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 4, fraction = 2) BigDecimal loadValue,
		@Size(max = EXERCISE_NOTE_MAX) String note) {

		PlannedExercise {
			note = orNull(note);
		}

		/** RPE runs from 1 to 10; kg and % of max are bounded by the digits alone. */
		@AssertTrue(message = "an RPE is at most 10")
		boolean isLoadValueInRange() {
			return loadType != LoadType.RPE || loadValue == null || loadValue.compareTo(BigDecimal.TEN) <= 0;
		}

	}

	/** The coach's text as typed, or null when there is none to show. */
	private static String orNull(String text) {
		return text == null || text.isBlank() ? null : text;
	}

}
