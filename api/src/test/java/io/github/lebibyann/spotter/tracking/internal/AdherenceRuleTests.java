package io.github.lebibyann.spotter.tracking.internal;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.CycleAdherence;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.Log;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.Session;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.Status;
import io.github.lebibyann.spotter.tracking.internal.AdherenceRule.WeekAdherence;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** R5, without Spring. */
class AdherenceRuleTests {

	private static final LocalDate TODAY = LocalDate.parse("2026-12-16");

	private static final UUID CYCLE = UUID.fromString("00000000-0000-0000-0000-000000000001");

	private static final UUID NEXT_CYCLE = UUID.fromString("00000000-0000-0000-0000-000000000002");

	@Test
	void anOddNumberOfSetsRoundsHalfUp() {
		assertThat(AdherenceRule.done(new Log(2, 5))).isFalse();
		assertThat(AdherenceRule.done(new Log(3, 5))).isTrue();
		assertThat(AdherenceRule.done(new Log(0, 1))).isFalse();
		assertThat(AdherenceRule.done(new Log(1, 1))).isTrue();
	}

	@Test
	void anEvenNumberOfSetsNeedsExactlyHalf() {
		assertThat(AdherenceRule.done(new Log(1, 4))).isFalse();
		assertThat(AdherenceRule.done(new Log(2, 4))).isTrue();
		assertThat(AdherenceRule.done(new Log(4, 4))).isTrue();
	}

	@Test
	void moreSetsThanPlannedStillCountOnce() {
		var adherence = AdherenceRule.perCycle(List.of(logged(CYCLE, 1, TODAY, 9, 4)), TODAY);

		assertThat(adherence).extracting(CycleAdherence::adherence).containsExactly(new Adherence(1, 1));
	}

	@Test
	void aSessionNotLoggedIsNotDone() {
		var adherence = AdherenceRule.perCycle(List.of(notLogged(CYCLE, 1, TODAY)), TODAY);

		assertThat(adherence).extracting(CycleAdherence::adherence).containsExactly(new Adherence(0, 1));
	}

	@Test
	void eachWeekAndTheCycleCountSessionsDoneOverSessionsPlanned() {
		var sessions = List.of(
			logged(CYCLE, 1, TODAY.minusDays(9), 3, 5),
			logged(CYCLE, 1, TODAY.minusDays(7), 2, 5),
			notLogged(CYCLE, 1, TODAY.minusDays(5)),
			logged(CYCLE, 2, TODAY.minusDays(2), 2, 4),
			logged(CYCLE, 2, TODAY, 4, 4));

		var adherence = AdherenceRule.perCycle(sessions, TODAY);

		assertThat(adherence).singleElement().satisfies(cycle -> {
			assertThat(cycle.cycleId()).isEqualTo(CYCLE);
			assertThat(cycle.adherence()).isEqualTo(new Adherence(3, 5));
			assertThat(cycle.weeks()).containsExactly(new WeekAdherence(1, new Adherence(1, 3)),
				new WeekAdherence(2, new Adherence(2, 2)));
		});
	}

	@Test
	void aSessionStillAheadCountsOnlyOnceLogged() {
		var sessions = List.of(
			notLogged(CYCLE, 1, TODAY),
			notLogged(CYCLE, 1, TODAY.plusDays(2)),
			logged(CYCLE, 1, TODAY.plusDays(4), 3, 3),
			notLogged(CYCLE, 2, TODAY.plusDays(7)));

		var adherence = AdherenceRule.perCycle(sessions, TODAY);

		assertThat(adherence).singleElement().satisfies(cycle -> {
			assertThat(cycle.adherence()).isEqualTo(new Adherence(1, 2));
			assertThat(cycle.weeks()).containsExactly(new WeekAdherence(1, new Adherence(1, 2)));
		});
	}

	@Test
	void aCycleWithNothingDueYetIsLeftOut() {
		var adherence = AdherenceRule.perCycle(List.of(notLogged(CYCLE, 1, TODAY.plusDays(1))), TODAY);

		assertThat(adherence).isEmpty();
	}

	@Test
	void eachCycleCountsItsOwnWeeksInTheOrderTheyStarted() {
		var sessions = List.of(
			logged(NEXT_CYCLE, 1, TODAY, 3, 3),
			notLogged(CYCLE, 1, TODAY.minusDays(14)),
			logged(CYCLE, 2, TODAY.minusDays(7), 3, 3));

		var adherence = AdherenceRule.perCycle(sessions, TODAY);

		assertThat(adherence).containsExactly(
			new CycleAdherence(CYCLE, new Adherence(1, 2),
				List.of(new WeekAdherence(1, new Adherence(0, 1)), new WeekAdherence(2, new Adherence(1, 1)))),
			new CycleAdherence(NEXT_CYCLE, new Adherence(1, 1), List.of(new WeekAdherence(1, new Adherence(1, 1)))));
	}

	private static Session logged(UUID cycle, int week, LocalDate on, int setsLogged, int setsPlanned) {
		return new Session(cycle, week, on, Optional.of(new Log(setsLogged, setsPlanned)));
	}

	private static Session notLogged(UUID cycle, int week, LocalDate on) {
		return new Session(cycle, week, on, Optional.empty());
	}

	@Test
	void aDoneSessionIsShortWithAMarkAndDoneWithout() {
		var done = new Session(CYCLE, 1, TODAY.minusDays(1), Optional.of(new Log(3, 5)));

		assertThat(AdherenceRule.status(done, false, TODAY)).contains(Status.DONE);
		assertThat(AdherenceRule.status(done, true, TODAY)).contains(Status.SHORT);
	}

	@Test
	void aPastSessionNotDoneIsMissedEvenWhenLogged() {
		assertThat(AdherenceRule.status(new Session(CYCLE, 1, TODAY.minusDays(1), Optional.empty()), false, TODAY))
			.contains(Status.MISSED);
		assertThat(AdherenceRule.status(new Session(CYCLE, 1, TODAY.minusDays(1), Optional.of(new Log(2, 5))), true,
				TODAY))
			.contains(Status.MISSED);
	}

	@Test
	void todayAndLaterHaveNoStatusUntilDone() {
		for (var on : List.of(TODAY, TODAY.plusDays(3))) {
			assertThat(AdherenceRule.status(new Session(CYCLE, 1, on, Optional.empty()), false, TODAY)).isEmpty();
			assertThat(AdherenceRule.status(new Session(CYCLE, 1, on, Optional.of(new Log(2, 5))), false, TODAY)).isEmpty();
			assertThat(AdherenceRule.status(new Session(CYCLE, 1, on, Optional.of(new Log(5, 5))), false, TODAY))
				.contains(Status.DONE);
		}
	}

}
