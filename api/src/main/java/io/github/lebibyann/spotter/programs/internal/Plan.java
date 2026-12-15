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
 * exercises. Stored whole as JSON. The size limits only keep one request bounded.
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

	record PlannedSession(@NotNull @Size(max = 30) List<@NotNull @Valid PlannedExercise> exercises) {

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
		@NotNull @DecimalMin(value = "0", inclusive = false) @Digits(integer = 4, fraction = 2) BigDecimal loadValue) {

		/** RPE runs from 1 to 10; kg and % of max are bounded by the digits alone. */
		@AssertTrue(message = "an RPE is at most 10")
		boolean isLoadValueInRange() {
			return loadType != LoadType.RPE || loadValue == null || loadValue.compareTo(BigDecimal.TEN) <= 0;
		}

	}

}
