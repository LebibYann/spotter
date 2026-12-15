package io.github.lebibyann.spotter.programs.internal;

import io.github.lebibyann.spotter.programs.internal.DatedSession.Position;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * R2: what an athlete's plan becomes when the coach publishes a new version (D6, D31). Sessions are
 * matched by their position in the version. A session moves only if it is upcoming, not logged and
 * not edited by hand; every other session keeps what it had.
 */
final class VersionMove {

	private VersionMove() {
	}

	/** A session of the athlete's plan, as R2 needs to see it. */
	record Current(UUID id, int week, int session, LocalDate on, boolean logged, boolean editedByHand) {

		Position position() {
			return new Position(week, session);
		}

		boolean movable(LocalDate today) {
			return !logged && !editedByHand && !on.isBefore(today);
		}

	}

	sealed interface Change {
	}

	/** The new version plans a session the athlete's plan does not have yet. */
	record Add(DatedSession next) implements Change {
	}

	/** The session takes the new version's content and date. */
	record Replace(UUID id, DatedSession next) implements Change {
	}

	/** The new version no longer plans this session. */
	record Drop(UUID id) implements Change {
	}

	/**
	 * @param plan the assignment's sessions now
	 * @param next the new version's sessions, dated from the assignment's start
	 * @param endOn the day a later assignment takes over, if any: nothing is planned from then
	 */
	static List<Change> changes(List<Current> plan, List<DatedSession> next, LocalDate today, Optional<LocalDate> endOn) {
		Map<Position, Current> byPosition = plan.stream()
			.collect(Collectors.toMap(Current::position, Function.identity()));
		var changes = new ArrayList<Change>();
		var kept = new HashSet<Position>();
		for (var session : next) {
			if (endOn.isPresent() && !session.on().isBefore(endOn.get())) {
				continue;
			}
			var current = byPosition.get(session.position());
			if (current == null) {
				if (!session.on().isBefore(today)) {
					changes.add(new Add(session));
				}
				continue;
			}
			kept.add(session.position());
			if (current.movable(today)) {
				// A version that moves the session earlier than today would make it a missed one.
				var on = session.on().isBefore(today) ? current.on() : session.on();
				changes.add(new Replace(current.id(), new DatedSession(session.week(), session.session(), on,
					session.content())));
			}
		}
		plan.stream()
			.filter(current -> current.movable(today) && !kept.contains(current.position()))
			.forEach(current -> changes.add(new Drop(current.id())));
		return changes;
	}

}
