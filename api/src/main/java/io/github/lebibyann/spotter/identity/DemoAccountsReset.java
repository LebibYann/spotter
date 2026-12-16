package io.github.lebibyann.spotter.identity;

import java.util.Set;
import java.util.UUID;

/**
 * The demo is being reset (D41). Published inside the reset's transaction: each module deletes, before
 * the listener returns, every row it keeps for these accounts. A listener that deletes rows another
 * module's rows point to orders itself after that module's listener.
 */
public record DemoAccountsReset(Set<UUID> accountIds) {

	public DemoAccountsReset {
		accountIds = Set.copyOf(accountIds);
	}

}
