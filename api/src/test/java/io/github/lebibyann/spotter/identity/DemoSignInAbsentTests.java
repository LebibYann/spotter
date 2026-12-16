package io.github.lebibyann.spotter.identity;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.lebibyann.spotter.Api;
import io.github.lebibyann.spotter.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.http.HttpStatus;

/** Where the demo is not enabled, the default, the demo sign-in does not exist (D39). */
@IntegrationTest
class DemoSignInAbsentTests {

	@Autowired
	private Api api;

	@Autowired
	private ApplicationContext context;

	@Test
	void theDemoRoutesAnswer404() {
		assertThat(api.anonymous().get().uri("/api/v1/auth/demo").retrieve().toBodilessEntity().getStatusCode())
			.isEqualTo(HttpStatus.NOT_FOUND);
		for (var role : new String[] { "coach", "athlete" }) {
			assertThat(api.anonymous().post().uri("/api/v1/auth/demo/" + role).retrieve().toBodilessEntity()
				.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		}
	}

	@Test
	void noDemoAccountsAreSeeded() {
		assertThat(context.getBeanNamesForType(DemoAccounts.class)).isEmpty();
	}

}
