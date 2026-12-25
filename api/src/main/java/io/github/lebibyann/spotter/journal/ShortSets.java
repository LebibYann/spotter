package io.github.lebibyann.spotter.journal;

import io.github.lebibyann.spotter.programs.PlannedSessionView;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Which logged sessions fell short of their plan (R9), for {@code tracking}'s adherence status. */
public interface ShortSets {

	/**
	 * The ids of the given planned sessions whose log has at least one R9 mark, on a set or on an
	 * exercise logged with fewer sets than planned: the marks the sessions view shows. A session not
	 * logged is never in it.
	 */
	Set<UUID> marked(UUID athleteId, List<PlannedSessionView> planned);

}
