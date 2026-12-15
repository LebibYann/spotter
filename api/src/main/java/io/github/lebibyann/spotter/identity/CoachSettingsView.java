package io.github.lebibyann.spotter.identity;

/**
 * What a coach decided about who may ask them (D30, D32).
 *
 * @param maxAthletes the most athletes the coach takes at once; null means no limit
 * @param autoAccept accept requests until {@code maxAthletes} is reached
 * @param acceptsSubscriptions whether athletes may request a subscription at all
 * @param acceptsExternalReviews whether athletes the coach does not coach may request a review
 */
public record CoachSettingsView(
	Integer maxAthletes, boolean autoAccept, boolean acceptsSubscriptions, boolean acceptsExternalReviews) {

	/** What a coach has before they save anything: no limit, no auto-accept, subscriptions on. */
	public static CoachSettingsView defaults() {
		return new CoachSettingsView(null, false, true, false);
	}

	/** Whether a coach with this many athletes now takes new subscription requests (D29, D30). */
	public boolean takesSubscriptions(int activeAthletes) {
		return acceptsSubscriptions && (maxAthletes == null || activeAthletes < maxAthletes);
	}

}
