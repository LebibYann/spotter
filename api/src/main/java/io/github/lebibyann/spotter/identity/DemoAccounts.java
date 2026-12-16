package io.github.lebibyann.spotter.identity;

/**
 * The seeded accounts of the demo (D39, D41). The bean exists only where {@code spotter.demo.enabled}
 * is true.
 */
public interface DemoAccounts {

	/**
	 * Creates the demo accounts if they are missing, then publishes {@link DemoAccountsReset} so each
	 * module deletes what it keeps for them, and deletes their subscriptions, profile and settings. The
	 * accounts keep their ids, so a visitor signed in before the reset stays signed in.
	 *
	 * @throws IllegalStateException if a demo email belongs to an account that is not a demo account
	 */
	DemoCast reset();

}
