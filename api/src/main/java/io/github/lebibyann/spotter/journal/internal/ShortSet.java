package io.github.lebibyann.spotter.journal.internal;

import io.github.lebibyann.spotter.journal.internal.SessionLogService.Target;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/** When a logged set falls short of what was planned (R9). A pure function: the target arrives as an argument. */
final class ShortSet {

	/** How a set fell short. */
	enum Mark {
		LOAD_BELOW_TARGET, REPS_MISSING, RPE_ABOVE_PLAN
	}

	private ShortSet() {
	}

	/**
	 * A load below a target in kg, fewer reps than planned, or an RPE at least one above a planned RPE.
	 * Without a target in kg (no max, or not recorded) no load is compared; a set with no RPE is never
	 * marked on RPE.
	 */
	static Set<Mark> of(Target target, int plannedReps, LoggedSet set) {
		var marks = EnumSet.noneOf(Mark.class);
		if (target.kind() == Target.Kind.KG && set.kg().compareTo(target.value()) < 0) {
			marks.add(Mark.LOAD_BELOW_TARGET);
		}
		if (set.reps() < plannedReps) {
			marks.add(Mark.REPS_MISSING);
		}
		if (target.kind() == Target.Kind.RPE && set.rpe() != null
				&& set.rpe().subtract(target.value()).compareTo(BigDecimal.ONE) >= 0) {
			marks.add(Mark.RPE_ABOVE_PLAN);
		}
		return marks;
	}

	/** Every mark of the exercise's sets, and missing reps when fewer sets were logged than planned. */
	static Set<Mark> ofExercise(int plannedSets, Collection<? extends Collection<Mark>> setMarks) {
		var marks = EnumSet.noneOf(Mark.class);
		setMarks.forEach(marks::addAll);
		if (setMarks.size() < plannedSets) {
			marks.add(Mark.REPS_MISSING);
		}
		return marks;
	}

}
