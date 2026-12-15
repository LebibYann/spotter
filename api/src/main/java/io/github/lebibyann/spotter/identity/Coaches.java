package io.github.lebibyann.spotter.identity;

import java.util.UUID;

/** Reads coach settings for other modules. */
public interface Coaches {

	/**
	 * The settings a coach saved, or the defaults if they saved none. It does not check that the id
	 * names a coach: ask {@link Accounts#find(UUID)} first.
	 */
	CoachSettingsView settingsOf(UUID coachId);

}
