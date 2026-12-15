package io.github.lebibyann.spotter.identity;

import java.util.List;
import java.util.UUID;

/** Who coaches whom, for other modules that check a coach's access to an athlete's data (R1, D30). */
public interface Roster {

	/** True only while the athlete's subscription to this coach is active. */
	boolean coaches(UUID coachId, UUID athleteId);

	/** The coach's athletes with an active subscription, by name. */
	List<AccountView> athletesOf(UUID coachId);

}
