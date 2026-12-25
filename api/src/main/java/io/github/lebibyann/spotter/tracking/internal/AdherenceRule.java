package io.github.lebibyann.spotter.tracking.internal;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Adherence (R5): sessions done over sessions planned, per week and per cycle. A session counts as done
 * once at least half its sets are logged, rounded up (D36): 3 of 5 sets, 2 of 4. It counts what is
 * logged now: a correction changes it for 72 h, then the log is locked and no longer does (D37, R6).
 */
final class AdherenceRule {

	private AdherenceRule() {
	}

	/**
	 * One planned session of a cycle.
	 *
	 * @param cycleId the assignment the session belongs to: one cycle until coaches define their own
	 * @param week the session's week in its cycle, from 1, counted from the assignment's start
	 * @param log what the athlete logged, if anything
	 */
	record Session(UUID cycleId, int week, LocalDate on, Optional<Log> log) {
	}

	/** Sets logged against sets planned, as the journal counted them. */
	record Log(int setsLogged, int setsPlanned) {
	}

	record WeekAdherence(int week, Adherence adherence) {
	}

	record CycleAdherence(UUID cycleId, Adherence adherence, List<WeekAdherence> weeks) {
	}

	static boolean done(Log log) {
		return log.setsLogged() >= Math.ceilDiv(log.setsPlanned(), 2);
	}

	/** How one planned session went, as the coach's strip shows it. */
	enum Status {
		/** Done (R5) with no R9 mark. */
		DONE,
		/** Done (R5) with at least one R9 mark. */
		SHORT,
		/** Before today and not done (R5), logged or not. */
		MISSED
	}

	/**
	 * A session done under R5 is {@code SHORT} when its log has an R9 mark, else {@code DONE}, whatever its
	 * date. One not done is {@code MISSED} once its date is before {@code today} (D44); today's and later
	 * ones have no status yet.
	 *
	 * @param marked whether the session's log has at least one R9 mark
	 */
	static Optional<Status> status(Session session, boolean marked, LocalDate today) {
		if (session.log().map(AdherenceRule::done).orElse(false)) {
			return Optional.of(marked ? Status.SHORT : Status.DONE);
		}
		return session.on().isBefore(today) ? Optional.of(Status.MISSED) : Optional.empty();
	}

	/**
	 * Each cycle with something due, in the order its first session falls, and its weeks in order. A
	 * session counts once it is due, on or before {@code today}, or logged early. A week or a cycle with
	 * nothing counted is left out, so {@code planned} is never 0.
	 */
	static List<CycleAdherence> perCycle(List<Session> sessions, LocalDate today) {
		var cycles = new LinkedHashMap<UUID, TreeMap<Integer, Adherence>>();
		sessions.stream()
			.filter(session -> !session.on().isAfter(today) || session.log().isPresent())
			.sorted(Comparator.comparing(Session::on))
			.forEach(session -> cycles.computeIfAbsent(session.cycleId(), id -> new TreeMap<>())
				.merge(session.week(), Adherence.of(session.log().map(AdherenceRule::done).orElse(false)), Adherence::plus));
		var result = new ArrayList<CycleAdherence>();
		cycles.forEach((cycleId, weeks) -> {
			var total = weeks.values().stream().reduce(Adherence.NONE, Adherence::plus);
			result.add(new CycleAdherence(cycleId, total,
				weeks.entrySet().stream().map(week -> new WeekAdherence(week.getKey(), week.getValue())).toList()));
		});
		return List.copyOf(result);
	}

}
