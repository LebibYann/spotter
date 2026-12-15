package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.shared.security.CurrentUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class MeController {

	/** Who the token says the caller is. The front end uses it to pick the routes for the role. */
	@GetMapping("/api/v1/me")
	CurrentUser me(CurrentUser me) {
		return me;
	}

}
