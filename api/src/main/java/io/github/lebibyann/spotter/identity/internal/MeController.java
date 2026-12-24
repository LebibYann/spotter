package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.Accounts;
import io.github.lebibyann.spotter.shared.security.CurrentUser;
import io.github.lebibyann.spotter.shared.security.Role;
import io.github.lebibyann.spotter.shared.web.ResourceNotFound;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

	private final Accounts accounts;

	MeController(Accounts accounts) {
		this.accounts = accounts;
	}

	/** Who the caller is: the front end picks the routes for the role and shows the name in its user menu. */
	@GetMapping("/api/v1/me")
	Me me(CurrentUser me) {
		// A token whose account is gone answers 404, like any other resource that does not exist.
		return accounts.find(me.id()).map(account -> new Me(account.id(), account.role(), account.name()))
			.orElseThrow(ResourceNotFound::new);
	}

	record Me(UUID id, Role role, String name) {
	}

}
