package io.github.lebibyann.spotter.programs;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * One session of an athlete's plan.
 *
 * @param assignmentId the assignment that put the session in the plan
 * @param version the program version the session was copied from, or the latest version when the coach
 *     last edited it by hand
 * @param week the session's week in that version, from 1
 * @param session the session's place in its week, from 1
 * @param on the date the session is planned for
 * @param logged whether the athlete logged it: it keeps what was planned (R2)
 * @param editedByHand whether the coach edited it for this athlete: new versions leave it as edited (D31)
 * @param movedToVersion the version a publication moved this upcoming session to since it was first
 *     copied, or null: the athlete sees that it changed (D38, R2). Null once logged or edited by hand.
 * @param title the coach's title for the session, or null
 * @param note the coach's note on the session, or null
 */
public record PlannedSessionView(UUID id, UUID assignmentId, UUID programId, int version, int week, int session, LocalDate on,
		List<PlannedExerciseView> exercises, boolean logged, boolean editedByHand,
		Integer movedToVersion, String title, String note) {

	/**
	 * A load in {@link LoadType#PERCENT_OF_MAX} becomes kilograms through {@link TargetLoad} (R3).
	 * {@code note} is the coach's note on the exercise, or null.
	 */
	public record PlannedExerciseView(UUID exerciseId, int sets, int reps, int restSeconds, LoadType loadType,
			BigDecimal loadValue, String note) {
	}

}
