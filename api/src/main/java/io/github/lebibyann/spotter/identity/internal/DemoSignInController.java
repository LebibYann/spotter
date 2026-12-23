package io.github.lebibyann.spotter.identity.internal;

import io.github.lebibyann.spotter.shared.security.Role;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * The one-click demo sign-in (D39). Registered only where the demo is enabled; elsewhere these routes
 * do not exist and answer 404 like any unknown route. Public, like the other sign-in routes, and sets the same refresh cookie (D43).
 */
@RestController
@RequestMapping("/api/v1/auth/demo")
@ConditionalOnBooleanProperty("spotter.demo.enabled")
class DemoSignInController {

	private final DemoAccountService demo;
	private final RefreshCookie cookie;

	DemoSignInController(DemoAccountService demo, RefreshCookie cookie) {
		this.demo = demo;
		this.cookie = cookie;
	}

	/** Lets the sign-in page ask whether to offer the demo: 204 here, 404 where it does not run. */
	@GetMapping
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void available() {
	}

	@PostMapping("/coach")
	ResponseEntity<RefreshCookie.TokenResponse> coach() {
		return cookie.answer(HttpStatus.OK, demo.signIn(Role.COACH));
	}

	@PostMapping("/athlete")
	ResponseEntity<RefreshCookie.TokenResponse> athlete() {
		return cookie.answer(HttpStatus.OK, demo.signIn(Role.ATHLETE));
	}

}
