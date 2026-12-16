package io.github.lebibyann.spotter.identity;

import java.util.List;
import java.util.UUID;

/**
 * The demo accounts, by id. The demo sign-in "Try as athlete" signs in the first athlete.
 */
public record DemoCast(UUID coachId, List<UUID> athleteIds) {

	public DemoCast {
		athleteIds = List.copyOf(athleteIds);
	}

}
