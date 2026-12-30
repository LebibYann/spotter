package io.github.lebibyann.spotter.programs.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.github.lebibyann.spotter.programs.LoadType;
import io.github.lebibyann.spotter.programs.internal.Plan.PlannedExercise;
import io.github.lebibyann.spotter.programs.internal.Plan.PlannedSession;
import io.github.lebibyann.spotter.programs.internal.Plan.Week;
import io.github.lebibyann.spotter.programs.internal.VersionMove.Add;
import io.github.lebibyann.spotter.programs.internal.VersionMove.Current;
import io.github.lebibyann.spotter.programs.internal.VersionMove.Drop;
import io.github.lebibyann.spotter.programs.internal.VersionMove.Replace;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * R2: publishing moves each athlete's upcoming sessions to the new version, except sessions logged
 * or edited by hand, which keep what they had (D31).
 */
class VersionMoveTests {

	private static final LocalDate START = LocalDate.of(2026, 12, 7);
	private static final UUID SQUAT = UUID.randomUUID();

	// Week 1 plans Monday 7 and Thursday 10; today is Thursday 10.
	private static final LocalDate TODAY = START.plusDays(3);

	@Test
	void anUpcomingSessionMovesToTheNewVersion() {
		var thursday = current(1, 2, START.plusDays(3), false, false);

		var changes = VersionMove.changes(List.of(monday(), thursday), next(2), TODAY, Optional.empty());

		assertThat(changes).containsExactly(new Replace(thursday.id(), dated(1, 2, START.plusDays(3), 102)));
	}

	@Test
	void aLoggedSessionKeepsWhatWasPlanned() {
		var loggedToday = current(1, 2, TODAY, true, false);

		assertThat(VersionMove.changes(List.of(monday(), loggedToday), next(2), TODAY, Optional.empty())).isEmpty();
	}

	@Test
	void aSessionEditedByHandStaysAsEdited() {
		var edited = current(1, 2, TODAY, false, true);
		var editedAndLogged = current(1, 2, TODAY, true, true);

		assertThat(VersionMove.changes(List.of(monday(), edited), next(2), TODAY, Optional.empty())).isEmpty();
		assertThat(VersionMove.changes(List.of(monday(), editedAndLogged), next(2), TODAY, Optional.empty())).isEmpty();
	}

	@Test
	void aPastSessionNotLoggedStaysOnItsVersion() {
		var missedMonday = monday();
		var thursday = current(1, 2, TODAY, false, false);

		var changes = VersionMove.changes(List.of(missedMonday, thursday), next(2), TODAY, Optional.empty());

		assertThat(changes).extracting(change -> ((Replace) change).id()).containsExactly(thursday.id());
	}

	@Test
	void sessionsTheNewVersionAddsAreAddedFromToday() {
		var thursday = current(1, 2, TODAY, false, false);

		// Two weeks of three sessions: week 1 on days 0, 2 and 4, week 2 on days 7, 9 and 11.
		var changes = VersionMove.changes(List.of(monday(), thursday), next(3, 3), TODAY, Optional.empty());

		assertThat(changes).containsExactlyInAnyOrder(
			new Replace(thursday.id(), dated(1, 2, START.plusDays(3), 102)),
			new Add(dated(1, 3, START.plusDays(4), 103)),
			new Add(dated(2, 1, START.plusDays(7), 201)),
			new Add(dated(2, 2, START.plusDays(9), 202)),
			new Add(dated(2, 3, START.plusDays(11), 203)));
	}

	@Test
	void aSessionMovedEarlierThanTodayKeepsItsDate() {
		var friday = current(1, 3, START.plusDays(4), false, false);
		var today = START.plusDays(4);

		// Four sessions fall on days 0, 1, 3 and 5: session 3 would now be on day 3, already past.
		var changes = VersionMove.changes(List.of(friday), next(4), today, Optional.empty());

		assertThat(changes).contains(new Replace(friday.id(), dated(1, 3, START.plusDays(4), 103)));
	}

	@Test
	void upcomingSessionsTheNewVersionNoLongerHasAreDropped() {
		var thursday = current(1, 2, TODAY, false, false);
		var nextMonday = current(2, 1, START.plusDays(7), false, false);
		var loggedEarly = current(2, 2, START.plusDays(10), true, false);

		var changes = VersionMove.changes(List.of(monday(), thursday, nextMonday, loggedEarly), next(2), TODAY,
			Optional.empty());

		assertThat(changes).containsExactlyInAnyOrder(new Replace(thursday.id(), dated(1, 2, START.plusDays(3), 102)),
			new Drop(nextMonday.id()));
	}

	@Test
	void nothingIsAddedFromTheDayTheAssignmentEnds() {
		var endOn = START.plusDays(7);

		var changes = VersionMove.changes(List.of(monday()), next(1, 1), TODAY, Optional.of(endOn));

		assertThat(changes).isEmpty();
	}

	@Test
	void aWeeksSessionsSpreadOverItsSevenDays() {
		assertThat(days(SessionDates.of(plan(1), START))).containsExactly(0);
		assertThat(days(SessionDates.of(plan(2), START))).containsExactly(0, 3);
		assertThat(days(SessionDates.of(plan(3), START))).containsExactly(0, 2, 4);
		assertThat(days(SessionDates.of(plan(7), START))).containsExactly(0, 1, 2, 3, 4, 5, 6);
		assertThat(days(SessionDates.of(plan(2, 1), START))).containsExactly(0, 3, 7);
		assertThat(SessionDates.of(plan(2, 1), START)).extracting(DatedSession::week, DatedSession::session)
			.containsExactly(tuple(1, 1), tuple(1, 2), tuple(2, 1));
	}

	private static List<Integer> days(List<DatedSession> sessions) {
		return sessions.stream().map(s -> (int) ChronoUnit.DAYS.between(START, s.on())).toList();
	}

	private static Current monday() {
		return current(1, 1, START, false, false);
	}

	private static Current current(int week, int session, LocalDate on, boolean logged, boolean editedByHand) {
		return new Current(UUID.randomUUID(), week, session, on, logged, editedByHand);
	}

	/** The new version's sessions, as dated for the assignment that started on {@link #START}. */
	private static List<DatedSession> next(int... sessionsPerWeek) {
		return SessionDates.of(plan(sessionsPerWeek), START);
	}

	/** Session s of week w plans a load of 100 w + s kg, so each session is told apart. */
	private static Plan plan(int... sessionsPerWeek) {
		var weeks = new ArrayList<Week>();
		for (var w = 1; w <= sessionsPerWeek.length; w++) {
			var sessions = new ArrayList<PlannedSession>();
			for (var s = 1; s <= sessionsPerWeek[w - 1]; s++) {
				sessions.add(session(100 * w + s));
			}
			weeks.add(new Week(sessions));
		}
		return new Plan(weeks);
	}

	private static DatedSession dated(int week, int session, LocalDate on, int kg) {
		return new DatedSession(week, session, on, session(kg));
	}

	private static PlannedSession session(int kg) {
		return new PlannedSession(null, null, List.of(new PlannedExercise(SQUAT, 5, 5, 180, LoadType.KG, BigDecimal.valueOf(kg), null)));
	}

}
