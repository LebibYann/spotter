package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.identity.internal.AuthController.TokenResponse;
import io.github.lebibyann.spotter.shared.security.Role;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The one-click demo sign-in (D39). Registered only where the demo is enabled; elsewhere these routes
 * do not exist and answer 404 like any unknown route. Public, like the other sign-in routes.
 */
@RestController
@RequestMapping("/api/v1/auth/demo")
@ConditionalOnBooleanProperty("spotter.demo.enabled")
class DemoSignInController {

	private final DemoAccountService demo;

	DemoSignInController(DemoAccountService demo) {
		this.demo = demo;
	}

	/** Lets the sign-in page ask whether to offer the demo: 204 here, 404 where it does not run. */
	@GetMapping
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void available() {
	}

	@PostMapping("/coach")
	TokenResponse coach() {
		return new TokenResponse(demo.signIn(Role.COACH));
	}

	@PostMapping("/athlete")
	TokenResponse athlete() {
		return new TokenResponse(demo.signIn(Role.ATHLETE));
	}

}
