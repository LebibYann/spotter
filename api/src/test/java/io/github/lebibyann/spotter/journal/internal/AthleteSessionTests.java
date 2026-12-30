package io.github.lebibyann.spotter.journal.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.journal.internal.LoggedSession.PlannedTarget;
import io.github.lebibyann.spotter.journal.internal.SessionLogService.AthleteSession;
import io.github.lebibyann.spotter.journal.internal.SessionLogService.Target;
import io.github.lebibyann.spotter.journal.internal.SessionLogService.Target.Kind;
import io.github.lebibyann.spotter.journal.internal.ShortSet.Mark;
import io.github.lebibyann.spotter.programs.LoadType;
import io.github.lebibyann.spotter.programs.PlannedSessionView;
import io.github.lebibyann.spotter.programs.PlannedSessionView.PlannedExerciseView;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** How a log's sets line up with its planned exercises, without Spring. */
class AthleteSessionTests {

	private static final UUID SQUAT = UUID.randomUUID();

	@Test
	void anExercisePlannedTwiceTakesItsPlannedSetsInOrderAndItsLastOccurrenceTakesTheRest() {
		// A top set at 100 kg, then back-offs at 80 kg.
		var top = new PlannedExerciseView(SQUAT, 1, 3, 180, LoadType.KG, new BigDecimal("100"), null);
		var backOff = new PlannedExerciseView(SQUAT, 2, 5, 120, LoadType.KG, new BigDecimal("80"), null);
		var planned = new PlannedSessionView(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 1, 1, 1,
				LocalDate.of(2027, 1, 4), List.of(top, backOff), true, false, null, null, null);
		var sets = List.of(set("100", 3), set("80", 5), set("75", 5), set("80", 4));
		var log = new LoggedSession(UUID.randomUUID(), planned, sets,
				List.of(target("100"), target("80")), Instant.parse("2027-01-04T18:00:00Z"));

		var exercises = AthleteSession.of(planned, Map.of(), id -> Optional.empty(), Optional.of(log)).exercises();

		assertThat(exercises.get(0).done()).extracting(done -> done.kg().toPlainString()).containsExactly("100");
		assertThat(exercises.get(0).marks()).isEmpty();
		assertThat(exercises.get(1).done()).extracting(done -> done.kg().toPlainString())
			.containsExactly("80", "75", "80");
		assertThat(exercises.get(1).marks()).containsExactly(Mark.LOAD_BELOW_TARGET, Mark.REPS_MISSING);
	}

	private static LoggedSet set(String kg, int reps) {
		return new LoggedSet(SQUAT, new BigDecimal(kg), reps, new BigDecimal("8"));
	}

	private static PlannedTarget target(String kg) {
		return new PlannedTarget(SQUAT, new Target(Kind.KG, new BigDecimal(kg)));
	}

}
