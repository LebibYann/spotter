package io.github.lebibyann.spotter.journal.internal;

import static io.github.lebibyann.spotter.journal.internal.ShortSet.Mark.LOAD_BELOW_TARGET;
import static io.github.lebibyann.spotter.journal.internal.ShortSet.Mark.REPS_MISSING;
import static io.github.lebibyann.spotter.journal.internal.ShortSet.Mark.RPE_ABOVE_PLAN;
import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.journal.internal.SessionLogService.Target;
import io.github.lebibyann.spotter.journal.internal.SessionLogService.Target.Kind;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** R9, without Spring. */
class ShortSetTests {

	private static final Target KG_100 = new Target(Kind.KG, new BigDecimal("100"));

	private static final Target RPE_7 = new Target(Kind.RPE, new BigDecimal("7"));

	@Test
	void aSetAtTheTargetWithThePlannedRepsIsNotShort() {
		assertThat(ShortSet.of(KG_100, 5, set("100", 5, "9.5"))).isEmpty();
		assertThat(ShortSet.of(KG_100, 5, set("102.5", 6, "8"))).isEmpty();
	}

	@Test
	void aLoadBelowATargetInKgIsShort() {
		assertThat(ShortSet.of(KG_100, 5, set("97.5", 5, "8"))).containsExactly(LOAD_BELOW_TARGET);
	}

	@Test
	void fewerRepsThanPlannedAreShortAndASkippedSetIsToo() {
		assertThat(ShortSet.of(KG_100, 5, set("100", 4, "8"))).containsExactly(REPS_MISSING);
		assertThat(ShortSet.of(KG_100, 5, set("0", 0, "1"))).containsExactly(LOAD_BELOW_TARGET, REPS_MISSING);
	}

	@Test
	void anRpeOneAboveThePlannedRpeIsShortButHalfAPointIsNot() {
		assertThat(ShortSet.of(RPE_7, 10, set("60", 10, "8"))).containsExactly(RPE_ABOVE_PLAN);
		assertThat(ShortSet.of(RPE_7, 10, set("60", 10, "9"))).containsExactly(RPE_ABOVE_PLAN);
		assertThat(ShortSet.of(RPE_7, 10, set("60", 10, "7.5"))).isEmpty();
	}

	@Test
	void aSetWithNoRpeIsNeverMarkedOnRpe() {
		assertThat(ShortSet.of(RPE_7, 10, set("60", 10, null))).isEmpty();
	}

	@Test
	void anRpeIsNotComparedWhenThePlanIsInKg() {
		assertThat(ShortSet.of(KG_100, 5, set("100", 5, "10"))).isEmpty();
	}

	@Test
	void noLoadIsComparedWithoutAKnownTarget() {
		for (var kind : List.of(Kind.NO_MAX, Kind.NOT_RECORDED)) {
			assertThat(ShortSet.of(new Target(kind, null), 5, set("20", 5, "8"))).as(kind.name()).isEmpty();
		}
	}

	@Test
	void anExerciseCombinesItsSetsMarksAndMissesRepsWithFewerSetsThanPlanned() {
		assertThat(ShortSet.ofExercise(3, List.of(Set.of(RPE_ABOVE_PLAN), Set.of(LOAD_BELOW_TARGET), Set.of())))
			.containsExactly(LOAD_BELOW_TARGET, RPE_ABOVE_PLAN);
		assertThat(ShortSet.ofExercise(3, List.of(Set.of(), Set.of()))).containsExactly(REPS_MISSING);
		assertThat(ShortSet.ofExercise(2, List.of(Set.of(), Set.of(), Set.of()))).isEmpty();
	}

	private static LoggedSet set(String kg, int reps, String rpe) {
		return new LoggedSet(UUID.randomUUID(), new BigDecimal(kg), reps, rpe == null ? null : new BigDecimal(rpe));
	}

}
