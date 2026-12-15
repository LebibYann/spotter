package io.github.lebibyann.spotter.identity;

import java.util.Optional;
import java.util.UUID;

/** Reads accounts for other modules. */
public interface Accounts {

	Optional<AccountView> find(UUID id);

}
